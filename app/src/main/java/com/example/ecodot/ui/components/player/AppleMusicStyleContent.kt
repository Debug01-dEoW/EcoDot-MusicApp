package com.example.ecodot.ui.components.player
import com.example.ecodot.ui.theme.Timer
import com.example.ecodot.ui.theme.DragHandle
import com.example.ecodot.ui.theme.FastForward
import com.example.ecodot.ui.theme.FastRewind
import com.example.ecodot.ui.theme.Lyrics
import com.example.ecodot.ui.theme.MoreVert
import com.example.ecodot.ui.theme.OpenInFull
import com.example.ecodot.ui.theme.Pause
import com.example.ecodot.ui.theme.PlayArrow
import com.example.ecodot.ui.theme.Share
import com.example.ecodot.ui.theme.Star
import com.example.ecodot.ui.theme.StarBorder
import com.example.ecodot.ui.theme.VolumeMute
import com.example.ecodot.ui.theme.VolumeUp

import android.graphics.Bitmap
import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.example.ecodot.ui.components.AdaptiveMath
import com.example.ecodot.ui.components.FoldPosture
import com.example.ecodot.ui.components.LocalWindowInfo
import com.example.ecodot.ui.components.PlayerLayoutMode
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.ecodot.data.local.entities.Track
import com.example.ecodot.data.remote.YouTubeParser
import com.example.ecodot.ui.components.LiquidGlassCapsule
import com.example.ecodot.ui.components.LiquidGlassPlaybackButton
import com.example.ecodot.ui.components.LocalLiquidGlassEnabled
import com.example.ecodot.ui.components.PlaybackPauseBlurBox
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.example.ecodot.ui.components.ExplicitBadge
import com.example.ecodot.ui.components.heartBurst
import com.example.ecodot.ui.components.rememberHeartBurstState
import com.example.ecodot.ui.theme.EcoDotAmbientBackdrop
import com.example.ecodot.ui.theme.Headphones
import com.example.ecodot.ui.theme.Info
import com.example.ecodot.ui.theme.InterFontFamily
import com.example.ecodot.ui.theme.LocalEcoDotThemeTokens
import com.example.ecodot.ui.theme.PlaylistAdd
import com.example.ecodot.ui.theme.QueueMusic
import com.example.ecodot.ui.theme.Repeat
import com.example.ecodot.ui.theme.RepeatOne
import com.example.ecodot.ui.theme.Shuffle
import com.example.ecodot.ui.theme.SimpIcons
import com.example.ecodot.ui.theme.Tune
import com.example.ecodot.ui.theme.poppinsFamily
import com.example.ecodot.ui.viewmodel.LyricLine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext

enum class AppleMusicTab { MAIN, LYRICS, QUEUE }

private val AppleTrackInactive = Color.White.copy(alpha = 0.24f)

/**
 * SimpMusic-exact Apple Music Now Playing Style:
 * - Warm artwork-derived 6x6 smoothstep mesh + frosted album art backdrop
 * - Uncluttered top edge with single centered drag-handle grabber (zero floating buttons over art)
 * - Edge-to-edge swipeable artwork (HorizontalPager) dissolving gently via DstIn mask,
 *   switching seamlessly to responsive framed Video mode with subtitles & overlay controls
 * - Bare white Star / More actions, inline glowing Lyric Strip, expanding thin scrubber,
 *   live Headphones + real-time "140 kbps · 48 kHz" telemetry row, double-arrow transport,
 *   system media volume bar, SimpMusic dock [Lyrics | (Headphones | EQ | Info) | Queue],
 *   and device model footer (e.g. V2334).
 */
@Composable
fun AppleMusicStyleContent(
    track: Track,
    queue: List<Track>,
    currentQueueIndex: Int,
    queueSourceTitle: String,
    controller: MediaController?,
    isPlaying: Boolean,
    isLiked: Boolean,
    shuffleMode: Boolean,
    repeatMode: Int,
    endlessMode: Boolean,
    position: Long,
    duration: Long,
    dominantColor: Color,
    accentColor: Color,
    syncedLyrics: List<LyricLine>,
    plainLyrics: String?,
    isLyricsLoading: Boolean,
    isCrossfading: Boolean,
    isTrackAVideo: Boolean,
    autoMixState: AutoMixVisualState = AutoMixVisualState(),
    videoAspectRatio: Float,
    videoResizeMode: Int,
    streamBadgeLabel: String?,
    onBackClick: () -> Unit,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSelectQueueIndex: (Int) -> Unit,
    onMoveQueueItem: (Int, Int) -> Unit = { _, _ -> },
    onRemoveQueueItem: (Int, Track) -> Unit = { _, _ -> },
    onToggleLike: () -> Unit,
    onToggleShuffle: () -> Unit,
    onToggleRepeat: () -> Unit,
    onToggleEndlessMode: () -> Unit,
    onToggleVideoResizeMode: () -> Unit,
    onEnterVideoFullscreen: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenPlaylistPicker: () -> Unit,
    onOpenFullLyrics: () -> Unit,
    onOpenShareLyrics: () -> Unit,
    onOpenTrackInfo: () -> Unit,
    onOpenOptionsMenu: (Track) -> Unit,
    onOpenArtist: () -> Unit,
    onOpenOutputSheet: () -> Unit,
    formatDuration: (Long) -> String,
    modifier: Modifier = Modifier,
    positionProvider: (() -> Long)? = null,
    onOpenQueueItemOptions: ((Track, Int) -> Unit)? = null,
    onDismissDragDelta: (Float) -> Unit = {},
    onDismissDragEnd: (Float) -> Unit = {},
    onDismissDragCancel: () -> Unit = {}
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val view = LocalView.current
    val tokens = LocalEcoDotThemeTokens.current
    val readPosition = positionProvider ?: { position }

    var activeTab by rememberSaveable { mutableStateOf(AppleMusicTab.MAIN) }
    var showVideoOverlay by rememberSaveable { mutableStateOf(false) }
    var showCaptions by rememberSaveable { mutableStateOf(true) }
    var coverBitmap by remember { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(showVideoOverlay, isPlaying, isTrackAVideo) {
        if (showVideoOverlay && isPlaying && isTrackAVideo) {
            delay(3000)
            showVideoOverlay = false
        }
    }

    val outputDeviceName by rememberActiveAudioOutputName()
    val seedColor = if (dominantColor == Color.Black) tokens.coolGradient else lerp(dominantColor, tokens.coolGradient, 0.20f)

    val backdropArtUrl = remember(track.id, track.albumArtUri, isTrackAVideo) {
        YouTubeParser.getHighResUrl(track.albumArtUri, isWide = isTrackAVideo) ?: track.albumArtUri
    }

    // Build smoothstepped 32x32 mesh ImageBitmap off UI thread when coverBitmap changes
    val meshBitmap by produceState<ImageBitmap?>(initialValue = null, coverBitmap, track.id) {
        val bmp = coverBitmap
        if (bmp == null || bmp.isRecycled) {
            value = null
            return@produceState
        }
        value = withContext(Dispatchers.Default) {
            runCatching {
                val srcPx = 60
                val scaled = Bitmap.createScaledBitmap(bmp, srcPx, srcPx, true)
                val pixels = IntArray(srcPx * srcPx)
                scaled.getPixels(pixels, 0, srcPx, 0, 0, srcPx, srcPx)
                val outPixels = PlayerStyleMath.buildSmoothedMeshPixels(pixels, srcPx, srcPx, gridSize = 6, outSize = 32)
                val mesh = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
                mesh.setPixels(outPixels, 0, 32, 0, 0, 32, 32)
                mesh.asImageBitmap()
            }.getOrNull()
        }
    }

    val backdropBrush = remember(seedColor) {
        Brush.verticalGradient(
            0f to PlayerStyleMath.appleMusicGradientColorAt(seedColor, 0f),
            0.52f to PlayerStyleMath.appleMusicGradientColorAt(seedColor, 0.42f),
            1f to PlayerStyleMath.appleMusicGradientColorAt(seedColor, 0.85f)
        )
    }

    var bottomClusterHeightDp by remember { mutableIntStateOf(355) }
    val statusBarHeight = with(density) { WindowInsets.statusBars.getTop(density).toDp() }

    val glassEnabled = LocalLiquidGlassEnabled.current
    val appleLayer = rememberLayerBackdrop()
    val appleBackdrop: Backdrop? = if (glassEnabled) appleLayer else null

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(tokens.background)
    ) {
        // ── 1. Warm Frosted Cover Art & 6x6 Smoothstep Mesh Backdrop ──────────
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (glassEnabled) Modifier.layerBackdrop(appleLayer) else Modifier)
        ) {
            var currentBackdropUrl by remember(backdropArtUrl) { mutableStateOf(backdropArtUrl) }
            val backdropPauseBlurDp by animateDpAsState(
                targetValue = if (!isPlaying) 24.dp else 14.dp,
                animationSpec = tween(420),
                label = "appleBgPauseBlur"
            )
            if (!currentBackdropUrl.isNullOrBlank()) {
                // Downsampled 128x128 art with dynamic blur scales cleanly for GPU 120Hz bokeh wash
                val blurMod = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    Modifier.blur(backdropPauseBlurDp)
                } else Modifier
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(currentBackdropUrl)
                        .size(128, 128)
                        .allowHardware(false)
                        .crossfade(450)
                        .build(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    onSuccess = { result ->
                        coverBitmap = result.result.drawable.toBitmap()
                    },
                    onError = {
                        val fallback = YouTubeParser.getFallbackThumbUrl(currentBackdropUrl)
                        if (fallback != null && fallback != currentBackdropUrl) {
                            currentBackdropUrl = fallback
                        }
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .then(blurMod)
                )
            }

            Crossfade(targetState = meshBitmap, animationSpec = tween(750), label = "meshFade") { bmp ->
                if (bmp != null) {
                    val meshMod = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        Modifier.blur(10.dp)
                    } else Modifier
                    Image(
                        bitmap = bmp,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        filterQuality = FilterQuality.High,
                        modifier = Modifier
                            .fillMaxSize()
                            .alpha(0.60f)
                            .then(meshMod)
                    )
                }
            }

            // Warm palette overlay keeping vibrant artwork hues intact from top to footer
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(backdropBrush)
                    .alpha(0.56f)
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        PlayerStyleMath.smoothScrimBrush(
                            from = Color.Black.copy(alpha = 0.04f),
                            to = Color.Black.copy(alpha = 0.22f),
                            startFraction = 0.50f,
                            endFraction = 1f
                        )
                    )
            )
            EcoDotAmbientBackdrop(
                isPlaying = isPlaying,
                coolColorOverride = seedColor,
                warmColorOverride = tokens.warmGradient,
                topIntensity = 0.45f,
                drawBaseBackground = false
            )
        }

        // ── 2. Body Content Crossfade (Adaptive Portrait / Two-Pane / Tabletop) ─
        val windowInfo = LocalWindowInfo.current
        val isCompactHeight = windowInfo.isCompactHeight

        when (windowInfo.playerLayoutMode) {
            PlayerLayoutMode.SIDE_BY_SIDE -> {
                val hingeWidth = if (windowInfo.foldPosture == FoldPosture.BOOK && windowInfo.hingeBoundsDp != null) {
                    windowInfo.hingeBoundsDp.widthDp.coerceAtLeast(16f).dp
                } else 20.dp

                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .displayCutoutPadding()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = if (isCompactHeight) 8.dp else 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Left Pane: Framed Artwork / Video (+ Title when browsing Lyrics/Queue)
                    Column(
                        modifier = Modifier
                            .weight(0.95f)
                            .fillMaxHeight(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .precisionSwipeDownToDismiss(
                                    enabled = activeTab == AppleMusicTab.MAIN,
                                    isTopHandleZone = false,
                                    onDragDelta = onDismissDragDelta,
                                    onDragEnd = onDismissDragEnd,
                                    onDragCancel = onDismissDragCancel
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            AppleMusicMainArtworkOrVideoLayer(
                                track = track,
                                queue = queue,
                                currentQueueIndex = currentQueueIndex,
                                controller = controller,
                                isPlaying = isPlaying,
                                isTrackAVideo = isTrackAVideo,
                                autoMixState = autoMixState,
                                accentColor = accentColor,
                                videoAspectRatio = videoAspectRatio,
                                videoResizeMode = videoResizeMode,
                                showVideoOverlay = showVideoOverlay,
                                showCaptions = showCaptions,
                                syncedLyrics = syncedLyrics,
                                position = position,
                                positionProvider = readPosition,
                                statusBarHeight = 0.dp,
                                bottomClusterHeightDp = 0,
                                isFramedCard = true,
                                onSelectQueueIndex = onSelectQueueIndex,
                                onToggleVideoOverlay = { showVideoOverlay = !showVideoOverlay },
                                onToggleCaptions = { showCaptions = !showCaptions },
                                onToggleVideoResizeMode = onToggleVideoResizeMode,
                                onEnterVideoFullscreen = onEnterVideoFullscreen,
                                onSeekBackward5s = { onSeekTo((readPosition() - 5000L).coerceAtLeast(0L)) },
                                onSeekForward5s = { onSeekTo((readPosition() + 5000L).coerceAtMost(duration.coerceAtLeast(1L))) }
                            )
                        }
                        if (activeTab != AppleMusicTab.MAIN) {
                            Spacer(modifier = Modifier.height(if (isCompactHeight) 4.dp else 10.dp))
                            AppleMusicTitleAndActionsRow(
                                track = track,
                                isLiked = isLiked,
                                onToggleLike = onToggleLike,
                                onOpenArtist = onOpenArtist,
                                onOpenOptions = { onOpenOptionsMenu(track) }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(hingeWidth))

                    // Right Pane: Centered Controls OR Inline Lyrics/Queue + Compact Dock
                    Column(
                        modifier = Modifier
                            .weight(1.05f)
                            .fillMaxHeight()
                            .widthIn(max = 520.dp)
                            .then(
                                if (activeTab == AppleMusicTab.MAIN && isCompactHeight) {
                                    Modifier.verticalScroll(rememberScrollState())
                                } else Modifier
                            ),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        if (activeTab == AppleMusicTab.MAIN) {
                            AppleMusicTitleAndActionsRow(
                                track = track,
                                isLiked = isLiked,
                                onToggleLike = onToggleLike,
                                onOpenArtist = onOpenArtist,
                                onOpenOptions = { onOpenOptionsMenu(track) }
                            )
                            Spacer(modifier = Modifier.height(if (isCompactHeight) 6.dp else 10.dp))
                            AppleMusicInlineLyricStrip(
                                syncedLyrics = syncedLyrics,
                                positionProvider = readPosition,
                                isPlaying = isPlaying,
                                accentColor = accentColor,
                                onClick = { if (syncedLyrics.isNotEmpty()) activeTab = AppleMusicTab.LYRICS }
                            )
                            Spacer(modifier = Modifier.height(if (isCompactHeight) 6.dp else 12.dp))
                        } else {
                            Crossfade(
                                targetState = activeTab,
                                animationSpec = tween(220),
                                label = "appleSideTab",
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                            ) { tab ->
                                when (tab) {
                                    AppleMusicTab.LYRICS -> {
                                        AppleMusicLyricsBody(
                                            track = track,
                                            isLiked = isLiked,
                                            syncedLyrics = syncedLyrics,
                                            plainLyrics = plainLyrics,
                                            isLyricsLoading = isLyricsLoading,
                                            position = position,
                                            positionProvider = readPosition,
                                            accentColor = accentColor,
                                            bottomPaddingDp = 0,
                                            showCompactHeader = false,
                                            backdrop = appleBackdrop,
                                            onToggleLike = onToggleLike,
                                            onOpenOptions = { onOpenOptionsMenu(track) },
                                            onOpenArtist = onOpenArtist,
                                            onSeekTo = onSeekTo,
                                            onOpenFullLyrics = onOpenFullLyrics,
                                            onOpenShareLyrics = onOpenShareLyrics
                                        )
                                    }
                                    AppleMusicTab.QUEUE -> {
                                        AppleMusicQueueBody(
                                            track = track,
                                            queue = queue,
                                            currentQueueIndex = currentQueueIndex,
                                            queueSourceTitle = queueSourceTitle,
                                            isLiked = isLiked,
                                            shuffleMode = shuffleMode,
                                            repeatMode = repeatMode,
                                            endlessMode = endlessMode,
                                            bottomPaddingDp = 0,
                                            showCompactHeader = false,
                                            backdrop = appleBackdrop,
                                            onToggleLike = onToggleLike,
                                            onOpenOptions = onOpenOptionsMenu,
                                            onOpenQueueItemOptions = onOpenQueueItemOptions,
                                            onOpenArtist = onOpenArtist,
                                            onOpenTrackInfo = onOpenTrackInfo,
                                            onOpenPlaylistPicker = onOpenPlaylistPicker,
                                            onToggleShuffle = onToggleShuffle,
                                            onToggleRepeat = onToggleRepeat,
                                            onToggleEndlessMode = onToggleEndlessMode,
                                            onSelectQueueIndex = onSelectQueueIndex,
                                            onMoveQueueItem = onMoveQueueItem,
                                            onRemoveQueueItem = onRemoveQueueItem
                                        )
                                    }
                                    AppleMusicTab.MAIN -> Unit
                                }
                            }
                            Spacer(modifier = Modifier.height(if (isCompactHeight) 4.dp else 8.dp))
                        }

                        AppleMusicBottomControlsCluster(
                            positionProvider = readPosition,
                            duration = duration,
                            isPlaying = isPlaying,
                            isCrossfading = isCrossfading,
                            isTrackAVideo = isTrackAVideo,
                            autoMixState = autoMixState,
                            streamBadgeLabel = streamBadgeLabel,
                            activeTab = activeTab,
                            hasLyrics = syncedLyrics.isNotEmpty() || !plainLyrics.isNullOrBlank(),
                            outputDeviceName = outputDeviceName,
                            isCompactHeight = isCompactHeight,
                            backdrop = appleBackdrop,
                            onSelectTab = { target ->
                                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                activeTab = if (activeTab == target) AppleMusicTab.MAIN else target
                            },
                            onSeekTo = onSeekTo,
                            onPlayPause = onPlayPause,
                            onPrevious = onPrevious,
                            onNext = onNext,
                            onOpenOutputSheet = onOpenOutputSheet,
                            onOpenEqualizer = onOpenEqualizer,
                            onOpenTrackInfo = onOpenTrackInfo,
                            formatDuration = formatDuration
                        )
                    }
                }
            }

            PlayerLayoutMode.TOP_BOTTOM_HINGE -> {
                val hingeTopDp = windowInfo.hingeBoundsDp?.topDp ?: (windowInfo.heightDp * 0.48f)
                val hingeGapDp = windowInfo.hingeBoundsDp?.heightDp?.coerceAtLeast(12f) ?: 16f

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .displayCutoutPadding()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                ) {
                    // Top Half above the horizontal crease
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(hingeTopDp.dp)
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                            .precisionSwipeDownToDismiss(
                                enabled = activeTab == AppleMusicTab.MAIN,
                                isTopHandleZone = false,
                                onDragDelta = onDismissDragDelta,
                                onDragEnd = onDismissDragEnd,
                                onDragCancel = onDismissDragCancel
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Crossfade(
                            targetState = activeTab,
                            animationSpec = tween(220),
                            label = "appleFlexTopTab",
                            modifier = Modifier.fillMaxSize()
                        ) { tab ->
                            when (tab) {
                                AppleMusicTab.MAIN -> AppleMusicMainArtworkOrVideoLayer(
                                    track = track,
                                    queue = queue,
                                    currentQueueIndex = currentQueueIndex,
                                    controller = controller,
                                    isPlaying = isPlaying,
                                    isTrackAVideo = isTrackAVideo,
                                    autoMixState = autoMixState,
                                    accentColor = accentColor,
                                    videoAspectRatio = videoAspectRatio,
                                    videoResizeMode = videoResizeMode,
                                    showVideoOverlay = showVideoOverlay,
                                    showCaptions = showCaptions,
                                    syncedLyrics = syncedLyrics,
                                    position = position,
                                    positionProvider = readPosition,
                                    statusBarHeight = 0.dp,
                                    bottomClusterHeightDp = 0,
                                    isFramedCard = true,
                                    onSelectQueueIndex = onSelectQueueIndex,
                                    onToggleVideoOverlay = { showVideoOverlay = !showVideoOverlay },
                                    onToggleCaptions = { showCaptions = !showCaptions },
                                    onToggleVideoResizeMode = onToggleVideoResizeMode,
                                    onEnterVideoFullscreen = onEnterVideoFullscreen,
                                    onSeekBackward5s = { onSeekTo((readPosition() - 5000L).coerceAtLeast(0L)) },
                                    onSeekForward5s = { onSeekTo((readPosition() + 5000L).coerceAtMost(duration.coerceAtLeast(1L))) }
                                )
                                AppleMusicTab.LYRICS -> AppleMusicLyricsBody(
                                    track = track,
                                    isLiked = isLiked,
                                    syncedLyrics = syncedLyrics,
                                    plainLyrics = plainLyrics,
                                    isLyricsLoading = isLyricsLoading,
                                    position = position,
                                    positionProvider = readPosition,
                                    accentColor = accentColor,
                                    bottomPaddingDp = 0,
                                    showCompactHeader = false,
                                    backdrop = appleBackdrop,
                                    onToggleLike = onToggleLike,
                                    onOpenOptions = { onOpenOptionsMenu(track) },
                                    onOpenArtist = onOpenArtist,
                                    onSeekTo = onSeekTo,
                                    onOpenFullLyrics = onOpenFullLyrics,
                                    onOpenShareLyrics = onOpenShareLyrics
                                )
                                AppleMusicTab.QUEUE -> AppleMusicQueueBody(
                                    track = track,
                                    queue = queue,
                                    currentQueueIndex = currentQueueIndex,
                                    queueSourceTitle = queueSourceTitle,
                                    isLiked = isLiked,
                                    shuffleMode = shuffleMode,
                                    repeatMode = repeatMode,
                                    endlessMode = endlessMode,
                                    bottomPaddingDp = 0,
                                    showCompactHeader = false,
                                    backdrop = appleBackdrop,
                                    onToggleLike = onToggleLike,
                                    onOpenOptions = onOpenOptionsMenu,
                                    onOpenQueueItemOptions = onOpenQueueItemOptions,
                                    onOpenArtist = onOpenArtist,
                                    onOpenTrackInfo = onOpenTrackInfo,
                                    onOpenPlaylistPicker = onOpenPlaylistPicker,
                                    onToggleShuffle = onToggleShuffle,
                                    onToggleRepeat = onToggleRepeat,
                                    onToggleEndlessMode = onToggleEndlessMode,
                                    onSelectQueueIndex = onSelectQueueIndex,
                                    onMoveQueueItem = onMoveQueueItem,
                                    onRemoveQueueItem = onRemoveQueueItem
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(hingeGapDp.dp))

                    // Bottom Half (Flex mode deck)
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.Center
                    ) {
                        AppleMusicTitleAndActionsRow(
                            track = track,
                            isLiked = isLiked,
                            onToggleLike = onToggleLike,
                            onOpenArtist = onOpenArtist,
                            onOpenOptions = { onOpenOptionsMenu(track) }
                        )
                        if (activeTab == AppleMusicTab.MAIN) {
                            Spacer(modifier = Modifier.height(6.dp))
                            AppleMusicInlineLyricStrip(
                                syncedLyrics = syncedLyrics,
                                positionProvider = readPosition,
                                isPlaying = isPlaying,
                                accentColor = accentColor,
                                onClick = { if (syncedLyrics.isNotEmpty()) activeTab = AppleMusicTab.LYRICS }
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        AppleMusicBottomControlsCluster(
                            positionProvider = readPosition,
                            duration = duration,
                            isPlaying = isPlaying,
                            isCrossfading = isCrossfading,
                            isTrackAVideo = isTrackAVideo,
                            autoMixState = autoMixState,
                            streamBadgeLabel = streamBadgeLabel,
                            activeTab = activeTab,
                            hasLyrics = syncedLyrics.isNotEmpty() || !plainLyrics.isNullOrBlank(),
                            outputDeviceName = outputDeviceName,
                            isCompactHeight = true,
                            backdrop = appleBackdrop,
                            onSelectTab = { target ->
                                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                activeTab = if (activeTab == target) AppleMusicTab.MAIN else target
                            },
                            onSeekTo = onSeekTo,
                            onPlayPause = onPlayPause,
                            onPrevious = onPrevious,
                            onNext = onNext,
                            onOpenOutputSheet = onOpenOutputSheet,
                            onOpenEqualizer = onOpenEqualizer,
                            onOpenTrackInfo = onOpenTrackInfo,
                            formatDuration = formatDuration
                        )
                    }
                }
            }

            PlayerLayoutMode.STACKED -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .precisionSwipeDownToDismiss(
                            enabled = activeTab == AppleMusicTab.MAIN,
                            isTopHandleZone = false,
                            excludeBottomHeightPx = {
                                with(density) { (bottomClusterHeightDp + 18).dp.toPx() }
                            },
                            onDragDelta = onDismissDragDelta,
                            onDragEnd = onDismissDragEnd,
                            onDragCancel = onDismissDragCancel
                        )
                ) {
                    Crossfade(
                        targetState = activeTab,
                        animationSpec = tween(260),
                        label = "appleMusicBodyTab",
                        modifier = Modifier.fillMaxSize()
                    ) { tab ->
                        when (tab) {
                            AppleMusicTab.MAIN -> {
                                AppleMusicMainArtworkOrVideoLayer(
                                    track = track,
                                    queue = queue,
                                    currentQueueIndex = currentQueueIndex,
                                    controller = controller,
                                    isPlaying = isPlaying,
                                    isTrackAVideo = isTrackAVideo,
                                    autoMixState = autoMixState,
                                    accentColor = accentColor,
                                    videoAspectRatio = videoAspectRatio,
                                    videoResizeMode = videoResizeMode,
                                    showVideoOverlay = showVideoOverlay,
                                    showCaptions = showCaptions,
                                    syncedLyrics = syncedLyrics,
                                    position = position,
                                    positionProvider = readPosition,
                                    statusBarHeight = statusBarHeight,
                                    bottomClusterHeightDp = bottomClusterHeightDp,
                                    onSelectQueueIndex = onSelectQueueIndex,
                                    onToggleVideoOverlay = { showVideoOverlay = !showVideoOverlay },
                                    onToggleCaptions = { showCaptions = !showCaptions },
                                    onToggleVideoResizeMode = onToggleVideoResizeMode,
                                    onEnterVideoFullscreen = onEnterVideoFullscreen,
                                    onSeekBackward5s = { onSeekTo((readPosition() - 5000L).coerceAtLeast(0L)) },
                                    onSeekForward5s = { onSeekTo((readPosition() + 5000L).coerceAtMost(duration.coerceAtLeast(1L))) }
                                )
                            }

                            AppleMusicTab.LYRICS -> {
                                AppleMusicLyricsBody(
                                    track = track,
                                    isLiked = isLiked,
                                    syncedLyrics = syncedLyrics,
                                    plainLyrics = plainLyrics,
                                    isLyricsLoading = isLyricsLoading,
                                    position = position,
                                    positionProvider = readPosition,
                                    accentColor = accentColor,
                                    bottomPaddingDp = bottomClusterHeightDp,
                                    backdrop = appleBackdrop,
                                    onToggleLike = onToggleLike,
                                    onOpenOptions = { onOpenOptionsMenu(track) },
                                    onOpenArtist = onOpenArtist,
                                    onSeekTo = onSeekTo,
                                    onOpenFullLyrics = onOpenFullLyrics,
                                    onOpenShareLyrics = onOpenShareLyrics
                                )
                            }

                            AppleMusicTab.QUEUE -> {
                                AppleMusicQueueBody(
                                    track = track,
                                    queue = queue,
                                    currentQueueIndex = currentQueueIndex,
                                    queueSourceTitle = queueSourceTitle,
                                    isLiked = isLiked,
                                    shuffleMode = shuffleMode,
                                    repeatMode = repeatMode,
                                    endlessMode = endlessMode,
                                    bottomPaddingDp = bottomClusterHeightDp,
                                    backdrop = appleBackdrop,
                                    onToggleLike = onToggleLike,
                                    onOpenOptions = onOpenOptionsMenu,
                                    onOpenQueueItemOptions = onOpenQueueItemOptions,
                                    onOpenArtist = onOpenArtist,
                                    onOpenTrackInfo = onOpenTrackInfo,
                                    onOpenPlaylistPicker = onOpenPlaylistPicker,
                                    onToggleShuffle = onToggleShuffle,
                                    onToggleRepeat = onToggleRepeat,
                                    onToggleEndlessMode = onToggleEndlessMode,
                                    onSelectQueueIndex = onSelectQueueIndex,
                                    onMoveQueueItem = onMoveQueueItem,
                                    onRemoveQueueItem = onRemoveQueueItem
                                )
                            }
                        }
                    }

                    // ── 3. Single Centered Grabber Handle (tap or precision swipe-down on all tabs) ──
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .statusBarsPadding()
                            .width(160.dp)
                            .height(40.dp)
                            .precisionSwipeDownToDismiss(
                                enabled = true,
                                isTopHandleZone = true,
                                onDragDelta = onDismissDragDelta,
                                onDragEnd = onDismissDragEnd,
                                onDragCancel = onDismissDragCancel
                            )
                            .clip(CircleShape)
                            .clickable { onBackClick() }
                            .padding(top = 12.dp),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        Box(
                            modifier = Modifier
                                .width(38.dp)
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.42f))
                        )
                    }

                    // ── 4. Pinned Bottom Controls Cluster & Apple Music Dock ──────────
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .widthIn(max = 560.dp)
                            .onGloballyPositioned { coords ->
                                bottomClusterHeightDp = with(density) { coords.size.height.toDp().value.toInt() }
                            }
                            .navigationBarsPadding()
                            .padding(bottom = 14.dp)
                    ) {
                        if (activeTab == AppleMusicTab.MAIN) {
                            AppleMusicTitleAndActionsRow(
                                track = track,
                                isLiked = isLiked,
                                onToggleLike = onToggleLike,
                                onOpenArtist = onOpenArtist,
                                onOpenOptions = { onOpenOptionsMenu(track) }
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            AppleMusicInlineLyricStrip(
                                syncedLyrics = syncedLyrics,
                                positionProvider = readPosition,
                                isPlaying = isPlaying,
                                accentColor = accentColor,
                                onClick = { if (syncedLyrics.isNotEmpty()) activeTab = AppleMusicTab.LYRICS }
                            )
                        }

                        AppleMusicBottomControlsCluster(
                            positionProvider = readPosition,
                            duration = duration,
                            isPlaying = isPlaying,
                            isCrossfading = isCrossfading,
                            isTrackAVideo = isTrackAVideo,
                            autoMixState = autoMixState,
                            streamBadgeLabel = streamBadgeLabel,
                            activeTab = activeTab,
                            hasLyrics = syncedLyrics.isNotEmpty() || !plainLyrics.isNullOrBlank(),
                            outputDeviceName = outputDeviceName,
                            backdrop = appleBackdrop,
                            onSelectTab = { target ->
                                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                activeTab = if (activeTab == target) AppleMusicTab.MAIN else target
                            },
                            onSeekTo = onSeekTo,
                            onPlayPause = onPlayPause,
                            onPrevious = onPrevious,
                            onNext = onNext,
                            onOpenOutputSheet = onOpenOutputSheet,
                            onOpenEqualizer = onOpenEqualizer,
                            onOpenTrackInfo = onOpenTrackInfo,
                            formatDuration = formatDuration
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AppleMusicMainArtworkOrVideoLayer(
    track: Track,
    queue: List<Track>,
    currentQueueIndex: Int,
    controller: MediaController?,
    isPlaying: Boolean,
    isTrackAVideo: Boolean,
    autoMixState: AutoMixVisualState = AutoMixVisualState(),
    accentColor: Color = Color.White,
    videoAspectRatio: Float,
    videoResizeMode: Int,
    showVideoOverlay: Boolean,
    showCaptions: Boolean,
    syncedLyrics: List<LyricLine>,
    position: Long,
    positionProvider: (() -> Long)? = null,
    statusBarHeight: Dp,
    bottomClusterHeightDp: Int,
    isFramedCard: Boolean = false,
    onSelectQueueIndex: (Int) -> Unit,
    onToggleVideoOverlay: () -> Unit,
    onToggleCaptions: () -> Unit,
    onToggleVideoResizeMode: () -> Unit,
    onEnterVideoFullscreen: () -> Unit,
    onSeekBackward5s: () -> Unit,
    onSeekForward5s: () -> Unit
) {
    val context = LocalContext.current
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val artworkHeight = minOf(maxWidth, maxHeight * 0.62f)
        val framedCardSize = minOf(maxWidth, maxHeight).coerceAtLeast(110.dp).coerceAtMost(420.dp)
        val topInset = if (isFramedCard) 0.dp else statusBarHeight

        if (isTrackAVideo) {
            BoxWithConstraints(
                modifier = Modifier
                    .align(Alignment.Center)
                    .fillMaxSize()
                    .then(if (!isFramedCard) Modifier.padding(bottom = (bottomClusterHeightDp + 14).dp) else Modifier)
            ) {
                val topChrome = if (isFramedCard) 4.dp else statusBarHeight + 28.dp
                val bounds = PlayerStyleMath.computeResponsiveVideoFrame(
                    maxWidthDp = maxWidth.value,
                    maxHeightDp = maxHeight.value,
                    topChromeDp = topChrome.value,
                    bottomGapDp = if (isFramedCard) 4f else 12f,
                    aspectRatio = videoAspectRatio
                )
                ResponsivePlayerVideoSurface(
                    controller = controller,
                    trackId = track.id,
                    videoResizeMode = videoResizeMode,
                    showControls = showVideoOverlay,
                    showCaptions = showCaptions,
                    syncedLyrics = syncedLyrics,
                    positionMs = position,
                    positionProvider = positionProvider ?: { position },
                    onToggleControls = onToggleVideoOverlay,
                    onToggleCaptions = onToggleCaptions,
                    onToggleResizeMode = onToggleVideoResizeMode,
                    onEnterFullscreen = onEnterVideoFullscreen,
                    onSeekBackward5s = onSeekBackward5s,
                    onSeekForward5s = onSeekForward5s,
                    fallbackArtUrl = track.albumArtUri,
                    isPlaying = isPlaying,
                    modifier = Modifier
                        .align(if (isFramedCard) Alignment.Center else Alignment.TopCenter)
                        .then(if (!isFramedCard) Modifier.padding(top = bounds.topDp.dp) else Modifier)
                        .size(width = bounds.widthDp.dp, height = bounds.heightDp.dp)
                        .then(if (bounds.isPortrait || isFramedCard) Modifier.clip(RoundedCornerShape(16.dp)) else Modifier)
                )
            }
        } else {
            val safeQueue = remember(queue, track) { if (queue.isNotEmpty()) queue else listOf(track) }
            val safeIndex = remember(safeQueue, currentQueueIndex) {
                currentQueueIndex.coerceIn(0, (safeQueue.size - 1).coerceAtLeast(0))
            }
            val pagerState = rememberPagerState(initialPage = safeIndex) { safeQueue.size }
            val latestSafeIndex by rememberUpdatedState(safeIndex)
            val latestSafeQueue by rememberUpdatedState(safeQueue)
            var programmaticTargetPage by remember { mutableIntStateOf(-1) }

            LaunchedEffect(safeIndex, safeQueue.size) {
                if (safeQueue.isNotEmpty() && pagerState.currentPage != safeIndex && !pagerState.isScrollInProgress) {
                    programmaticTargetPage = safeIndex
                    pagerState.scrollToPage(safeIndex)
                }
            }
            LaunchedEffect(pagerState) {
                snapshotFlow { pagerState.settledPage }
                    .distinctUntilChanged()
                    .collect { settled ->
                        if (settled == programmaticTargetPage) {
                            programmaticTargetPage = -1
                            return@collect
                        }
                        if (settled != latestSafeIndex && settled in latestSafeQueue.indices) {
                            onSelectQueueIndex(settled)
                        }
                    }
            }

            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
                beyondViewportPageCount = 1,
                key = { idx -> "${safeQueue.getOrNull(idx)?.id.orEmpty()}_$idx" }
            ) { page ->
                val pageTrack = safeQueue.getOrNull(page) ?: track
                val pageUrl = remember(pageTrack.id, pageTrack.albumArtUri) {
                    YouTubeParser.getHighResUrl(pageTrack.albumArtUri, isWide = false) ?: pageTrack.albumArtUri
                }
                var activeUrl by remember(pageUrl) { mutableStateOf(pageUrl) }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = topInset),
                    contentAlignment = if (isFramedCard) Alignment.Center else Alignment.TopCenter
                ) {
                    PlaybackPauseBlurBox(
                        isPlaying = isPlaying,
                        pausedBlurDp = 26.dp,
                        pausedScale = 1.05f,
                        pausedDimAlpha = 0.20f,
                        modifier = if (isFramedCard) {
                            Modifier
                                .size(framedCardSize)
                                .clip(RoundedCornerShape(20.dp))
                        } else {
                            Modifier
                                .align(Alignment.TopCenter)
                                .fillMaxWidth()
                                .height(artworkHeight)
                                .appleMusicDissolveEdges(topFraction = 0.08f, bottomFraction = 0.42f)
                        }
                    ) {
                        AutoMixCoverTransitionStage(
                            autoMixState = if (page == safeIndex) autoMixState else AutoMixVisualState(),
                            isTrackAVideo = isTrackAVideo,
                            isPlaying = isPlaying,
                            accentColor = accentColor,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            AsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(activeUrl)
                                    .size(720, 720)
                                    .crossfade(400)
                                    .build(),
                                contentDescription = pageTrack.title,
                                contentScale = ContentScale.Crop,
                                onError = {
                                    val fallback = YouTubeParser.getFallbackThumbUrl(activeUrl)
                                    if (fallback != null && fallback != activeUrl) activeUrl = fallback
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }
            }

            // Gentle wash under status bar and top grabber in full-bleed portrait mode
            if (!isFramedCard) {
                val washHeight = topInset + 36.dp
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(washHeight)
                        .background(
                            PlayerStyleMath.smoothScrimBrush(
                                from = Color.Black.copy(alpha = 0.36f),
                                to = Color.Transparent,
                                startFraction = 0f,
                                endFraction = 1f
                            )
                        )
                )
            }
        }
    }
}

private fun Modifier.appleMusicDissolveEdges(
    topFraction: Float,
    bottomFraction: Float
): Modifier = this
    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
    .drawWithContent {
        drawContent()
        val topSteps = 10
        val stops = mutableListOf<Pair<Float, Color>>()
        for (i in 0..topSteps) {
            val p = i / topSteps.toFloat()
            stops.add((p * topFraction) to Color.Black.copy(alpha = PlayerStyleMath.smoothstep(p)))
        }
        val bottomStart = (1f - bottomFraction).coerceIn(topFraction + 0.05f, 0.95f)
        val botSteps = 14
        for (i in 0..botSteps) {
            val p = i / botSteps.toFloat()
            val pos = bottomStart + (1f - bottomStart) * p
            stops.add(pos to Color.Black.copy(alpha = 1f - PlayerStyleMath.smoothstep(p)))
        }
        drawRect(
            brush = Brush.verticalGradient(colorStops = stops.toTypedArray()),
            blendMode = BlendMode.DstIn
        )
    }

@Composable
private fun AppleMusicTitleAndActionsRow(
    track: Track,
    isLiked: Boolean,
    onToggleLike: () -> Unit,
    onOpenArtist: () -> Unit,
    onOpenOptions: () -> Unit
) {
    val heartBurst = rememberHeartBurstState()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = track.title,
                    fontFamily = poppinsFamily,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1,
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .basicMarquee()
                )
                if (track.isExplicit || track.title.contains("explicit", ignoreCase = true)) {
                    Spacer(modifier = Modifier.width(6.dp))
                    ExplicitBadge()
                }
            }
            Text(
                text = track.artist,
                fontFamily = InterFontFamily,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Normal,
                color = Color.White.copy(alpha = 0.72f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .clickable(onClick = onOpenArtist)
                    .padding(top = 1.dp)
            )
        }

        Spacer(modifier = Modifier.width(8.dp))

        // Bare white icons matching SimpMusic Image 2
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .heartBurst(heartBurst)
                    .clip(CircleShape)
                    .clickable {
                        if (!isLiked) heartBurst.fire()
                        onToggleLike()
                    },
                contentAlignment = Alignment.Center
            ) {
                Crossfade(targetState = isLiked, label = "appleStarLike") { liked ->
                    Icon(
                        imageVector = if (liked) SimpIcons.Star else SimpIcons.StarBorder,
                        contentDescription = "Favorite",
                        tint = Color.White,
                        modifier = Modifier.size(23.dp)
                    )
                }
            }

            IconButton(
                onClick = onOpenOptions,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = SimpIcons.MoreVert,
                    contentDescription = "More options",
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@Composable
private fun AppleMusicInlineLyricStrip(
    syncedLyrics: List<LyricLine>,
    positionProvider: () -> Long,
    isPlaying: Boolean = true,
    accentColor: Color = Color.White,
    onClick: () -> Unit
) {
    val lyricsDisplayConfig = LocalLyricsDisplayConfig.current
    val readEffectivePosition: () -> Long = remember(positionProvider, lyricsDisplayConfig.offsetMs) {
        {
            LyricsTimingMath.effectiveLyricsPositionMs(
                positionProvider(),
                lyricsDisplayConfig.offsetMs
            )
        }
    }
    val activeIdx by remember(syncedLyrics, readEffectivePosition) {
        derivedStateOf {
            val pos = readEffectivePosition()
            if (syncedLyrics.isEmpty()) -1
            else syncedLyrics.indexOfLast { it.timeMs <= pos }
        }
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(24.dp)
            .padding(horizontal = 24.dp)
            .clickable(enabled = syncedLyrics.isNotEmpty(), onClick = onClick),
        contentAlignment = Alignment.CenterStart
    ) {
        AnimatedContent(
            targetState = activeIdx,
            transitionSpec = {
                (slideInVertically { it / 2 } + fadeIn(tween(240))) togetherWith
                    (slideOutVertically { -it / 2 } + fadeOut(tween(180))) using
                    SizeTransform(clip = false)
            },
            label = "appleLyricStrip"
        ) { idx ->
            val line = syncedLyrics.getOrNull(idx)
            if (line != null && line.text.isNotBlank()) {
                LetterSyncedActiveLyricText(
                    line = line,
                    nextLineTimeMs = syncedLyrics.getOrNull(idx + 1)?.timeMs,
                    readPosition = readEffectivePosition,
                    isPlaying = isPlaying,
                    accentColor = if (accentColor == Color.Black) Color.White else accentColor,
                    style = androidx.compose.ui.text.TextStyle(
                        fontFamily = poppinsFamily,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    inactiveAlpha = 0.52f,
                    modifier = Modifier.basicMarquee()
                )
            } else if (syncedLyrics.isNotEmpty()) {
                Text(
                    text = "• • •",
                    fontFamily = poppinsFamily,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.White.copy(alpha = 0.55f)
                )
            }
        }
    }
}

@Composable
private fun AppleMusicBottomControlsCluster(
    positionProvider: () -> Long,
    duration: Long,
    isPlaying: Boolean,
    isCrossfading: Boolean,
    isTrackAVideo: Boolean = false,
    autoMixState: AutoMixVisualState = AutoMixVisualState(),
    streamBadgeLabel: String?,
    activeTab: AppleMusicTab,
    hasLyrics: Boolean,
    outputDeviceName: String,
    isCompactHeight: Boolean = false,
    backdrop: Backdrop? = null,
    onSelectTab: (AppleMusicTab) -> Unit,
    onSeekTo: (Long) -> Unit,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onOpenOutputSheet: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenTrackInfo: () -> Unit,
    formatDuration: (Long) -> String
) {
    val (volumeFraction, setVolumeFraction) = rememberSystemMediaVolumeController()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
    ) {
        AppleMusicScrubberSection(
            positionProvider = positionProvider,
            duration = duration,
            isCrossfading = isCrossfading,
            isTrackAVideo = isTrackAVideo,
            autoMixState = autoMixState,
            streamBadgeLabel = streamBadgeLabel,
            onSeekTo = onSeekTo,
            formatDuration = formatDuration
        )

        Spacer(modifier = Modifier.height(if (isCompactHeight) 6.dp else 14.dp))

        // Crystal Liquid Glass FastRewind / Play-Pause / FastForward
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val sideSize = if (isCompactHeight) 50.dp else 56.dp
            val sideIcon = if (isCompactHeight) 24.dp else 28.dp
            val centerSize = if (isCompactHeight) 66.dp else 78.dp
            val centerIcon = if (isCompactHeight) 30.dp else 36.dp

            LiquidGlassPlaybackButton(
                icon = SimpIcons.FastRewind,
                contentDescription = "Previous",
                backdrop = backdrop,
                size = sideSize,
                iconSize = sideIcon,
                onClick = onPrevious
            )

            LiquidGlassPlaybackButton(
                icon = if (isPlaying) SimpIcons.Pause else SimpIcons.PlayArrow,
                contentDescription = if (isPlaying) "Pause" else "Play",
                backdrop = backdrop,
                size = centerSize,
                iconSize = centerIcon,
                iconOffsetX = if (!isPlaying) 1.5.dp else 0.dp,
                onClick = onPlayPause
            )

            LiquidGlassPlaybackButton(
                icon = SimpIcons.FastForward,
                contentDescription = "Next",
                backdrop = backdrop,
                size = sideSize,
                iconSize = sideIcon,
                onClick = onNext
            )
        }

        Spacer(modifier = Modifier.height(if (isCompactHeight) 6.dp else 12.dp))

        // Real hardware media volume slider on MAIN, LYRICS & QUEUE matching Images 2 & 3
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = SimpIcons.VolumeMute,
                contentDescription = "Mute volume",
                tint = Color.White.copy(alpha = 0.68f),
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            AppleMusicThinSlider(
                value = volumeFraction,
                activeColor = Color.White.copy(alpha = 0.90f),
                onValueChange = setVolumeFraction,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = SimpIcons.VolumeUp,
                contentDescription = "Increase volume",
                tint = Color.White.copy(alpha = 0.68f),
                modifier = Modifier.size(18.dp)
            )
        }

        Spacer(modifier = Modifier.height(if (isCompactHeight) 6.dp else 14.dp))

        val dockHeight = if (isCompactHeight) 40.dp else 44.dp
        val dockIconSize = if (isCompactHeight) 19.dp else 20.dp

        // Liquid Glass Apple Dock: Lyrics | [Headphones | EQ | Info] | Queue
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppleMusicDockButton(
                icon = SimpIcons.Lyrics,
                selected = activeTab == AppleMusicTab.LYRICS,
                enabled = hasLyrics || activeTab == AppleMusicTab.LYRICS,
                contentDescription = "Lyrics",
                backdrop = backdrop,
                size = dockHeight,
                onClick = { onSelectTab(AppleMusicTab.LYRICS) }
            )

            LiquidGlassCapsule(
                backdrop = backdrop,
                surfaceAlpha = 0.14f,
                blurDp = 14.dp,
                refractionHeightDp = 12.dp,
                refractionAmountDp = 22.dp,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                modifier = Modifier.height(dockHeight)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    AppleMusicDockCapsuleSegment(
                        icon = SimpIcons.Headphones,
                        contentDescription = "Audio output",
                        iconSize = dockIconSize,
                        compact = isCompactHeight,
                        onClick = onOpenOutputSheet
                    )
                    AppleMusicDockGlassDivider()
                    AppleMusicDockCapsuleSegment(
                        icon = SimpIcons.Tune,
                        contentDescription = "Equalizer",
                        iconSize = dockIconSize,
                        compact = isCompactHeight,
                        onClick = onOpenEqualizer
                    )
                    AppleMusicDockGlassDivider()
                    AppleMusicDockCapsuleSegment(
                        icon = SimpIcons.Info,
                        contentDescription = "Track details",
                        iconSize = dockIconSize,
                        compact = isCompactHeight,
                        onClick = onOpenTrackInfo
                    )
                }
            }

            AppleMusicDockButton(
                icon = SimpIcons.QueueMusic,
                selected = activeTab == AppleMusicTab.QUEUE,
                enabled = true,
                contentDescription = "Queue",
                backdrop = backdrop,
                size = dockHeight,
                onClick = { onSelectTab(AppleMusicTab.QUEUE) }
            )
        }

        if (!isCompactHeight) {
            Spacer(modifier = Modifier.height(10.dp))

            // Active Output Device Model Name Footer (e.g. V2334)
            Crossfade(
                targetState = outputDeviceName,
                animationSpec = tween(250),
                label = "outputFooter",
                modifier = Modifier.fillMaxWidth()
            ) { devName ->
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text(
                        text = devName,
                        fontFamily = poppinsFamily,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White.copy(alpha = 0.62f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onOpenOutputSheet)
                            .padding(horizontal = 12.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun AppleMusicDockButton(
    icon: ImageVector,
    selected: Boolean,
    enabled: Boolean,
    contentDescription: String,
    backdrop: Backdrop?,
    size: Dp = 44.dp,
    onClick: () -> Unit
) {
    val tint by animateColorAsState(
        targetValue = when {
            selected -> Color(0xFF1A1414)
            enabled -> Color.White.copy(alpha = 0.94f)
            else -> Color.White.copy(alpha = 0.36f)
        },
        label = "dockTint"
    )
    LiquidGlassPlaybackButton(
        icon = icon,
        contentDescription = contentDescription,
        backdrop = backdrop,
        size = size,
        iconSize = if (size < 42.dp) 19.dp else 21.dp,
        iconTint = tint,
        surfaceAlpha = 0.14f,
        blurDp = 14.dp,
        enabled = enabled,
        selected = selected,
        onClick = onClick
    )
}

@Composable
private fun AppleMusicDockCapsuleSegment(
    icon: ImageVector,
    contentDescription: String,
    iconSize: Dp,
    compact: Boolean,
    onClick: () -> Unit
) {
    val view = LocalView.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 1.20f else 1f,
        animationSpec = spring(dampingRatio = 0.48f, stiffness = 420f),
        label = "dockCapsuleSegScale"
    )
    Box(
        modifier = Modifier
            .size(width = if (compact) 38.dp else 44.dp, height = if (compact) 34.dp else 38.dp)
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(bounded = true, radius = 22.dp, color = Color.White.copy(alpha = 0.24f)),
                onClick = {
                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    onClick()
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        val effectiveIconSize = if (!LocalLiquidGlassEnabled.current) iconSize * 1.16f else iconSize
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = Color.White.copy(alpha = 0.94f),
            modifier = Modifier
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .size(effectiveIconSize)
        )
    }
}

@Composable
private fun AppleMusicDockGlassDivider() {
    if (!LocalLiquidGlassEnabled.current) return
    Box(
        modifier = Modifier
            .width(1.dp)
            .height(18.dp)
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color.White.copy(alpha = 0.28f),
                        Color.Transparent
                    )
                )
            )
    )
}

@Composable
private fun AppleMusicPressButton(
    icon: ImageVector,
    iconSize: Dp,
    contentDescription: String,
    onClick: () -> Unit
) {
    val view = LocalView.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 1.18f else 1f,
        animationSpec = spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMedium),
        label = "applePressScale"
    )
    Box(
        modifier = Modifier
            .size(iconSize + 20.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(bounded = false, radius = 34.dp),
                onClick = {
                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    onClick()
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = Color.White,
            modifier = Modifier.size(iconSize)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppleMusicThinSlider(
    value: Float,
    activeColor: Color,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    onValueChangeFinished: (() -> Unit)? = null
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val dragged by interactionSource.collectIsDraggedAsState()
    val trackHeight by animateDpAsState(
        targetValue = if (pressed || dragged) 14.dp else 7.5.dp,
        animationSpec = spring(dampingRatio = 0.52f, stiffness = 320f),
        label = "appleThinSliderHeight"
    )
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
        Slider(
            value = value.coerceIn(0f, 1f),
            onValueChange = onValueChange,
            onValueChangeFinished = onValueChangeFinished,
            interactionSource = interactionSource,
            modifier = modifier.height(22.dp),
            track = {
                val fraction = value.coerceIn(0f, 1f)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(trackHeight)
                        .clip(RoundedCornerShape(percent = 50))
                        .background(AppleTrackInactive)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(fraction)
                            .background(activeColor)
                    )
                }
            },
            thumb = {
                Spacer(Modifier.size(0.dp))
            }
        )
    }
}

@Composable
private fun AppleMusicCompactTrackHeader(
    track: Track,
    isLiked: Boolean,
    onToggleLike: () -> Unit,
    onOpenArtist: () -> Unit,
    onOpenOptions: () -> Unit
) {
    val context = LocalContext.current
    val thumbUrl = remember(track.id, track.albumArtUri) {
        YouTubeParser.getHighResUrl(track.albumArtUri, isWide = false) ?: track.albumArtUri
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(top = 12.dp, start = 20.dp, end = 16.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AsyncImage(
            model = ImageRequest.Builder(context)
                .data(thumbUrl)
                .size(160, 160)
                .crossfade(true)
                .build(),
            contentDescription = track.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(10.dp))
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = track.title,
                    fontFamily = poppinsFamily,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (track.isExplicit) {
                    Spacer(modifier = Modifier.width(6.dp))
                    ExplicitBadge()
                }
            }
            Text(
                text = track.artist,
                fontFamily = InterFontFamily,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Normal,
                color = Color.White.copy(alpha = 0.72f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clickable(onClick = onOpenArtist)
            )
        }
        Spacer(modifier = Modifier.width(6.dp))
        IconButton(onClick = onToggleLike, modifier = Modifier.size(36.dp)) {
            Icon(
                imageVector = if (isLiked) SimpIcons.Star else SimpIcons.StarBorder,
                contentDescription = "Favorite",
                tint = Color.White,
                modifier = Modifier.size(23.dp)
            )
        }
        IconButton(onClick = onOpenOptions, modifier = Modifier.size(36.dp)) {
            Icon(
                imageVector = SimpIcons.MoreVert,
                contentDescription = "Options",
                tint = Color.White,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
private fun AppleMusicLyricsBody(
    track: Track,
    isLiked: Boolean,
    syncedLyrics: List<LyricLine>,
    plainLyrics: String?,
    isLyricsLoading: Boolean,
    position: Long,
    accentColor: Color,
    bottomPaddingDp: Int,
    onToggleLike: () -> Unit,
    onOpenOptions: () -> Unit,
    onOpenArtist: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onOpenFullLyrics: () -> Unit,
    onOpenShareLyrics: () -> Unit,
    positionProvider: (() -> Long)? = null,
    showCompactHeader: Boolean = true,
    backdrop: Backdrop? = null
) {
    val lyricsDisplayConfig = LocalLyricsDisplayConfig.current
    var showSyncControls by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .then(if (bottomPaddingDp > 0) Modifier.padding(bottom = (bottomPaddingDp + 8).dp) else Modifier)
    ) {
        if (showCompactHeader) {
            AppleMusicCompactTrackHeader(
                track = track,
                isLiked = isLiked,
                onToggleLike = onToggleLike,
                onOpenArtist = onOpenArtist,
                onOpenOptions = onOpenOptions
            )
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            AnimatedLyricsGradientBackground(
                color = if (accentColor == Color.Black) Color(0xFF332244) else accentColor,
                artUrl = track.albumArtUri,
                isPlaying = LocalEcoDotThemeTokens.current.isPlaying,
                modifier = Modifier
                    .fillMaxSize()
                    .appleMusicVerticalFadeEdges(topFade = 44.dp, bottomFade = 44.dp)
                    .alpha(0.64f)
            )
            LyricsPanel(
                syncedLyrics = syncedLyrics,
                currentPosition = position,
                plainLyrics = plainLyrics,
                isLyricsLoading = isLyricsLoading,
                onSeek = onSeekTo,
                isFullScreen = false,
                useExpandedTypography = true,
                showAttributionFooter = true,
                verticalContentPadding = PaddingValues(top = 110.dp, bottom = 110.dp),
                horizontalLinePadding = 28.dp,
                backgroundColor = Color.Transparent,
                accentColor = if (accentColor == Color.Black) Color.White else accentColor,
                positionProvider = positionProvider,
                backdrop = backdrop
            )
        }

        // Dedicated non-overlapping Liquid Glass action strip for Line Synced pill, Share & Fullscreen
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            LiquidGlassCapsule(
                backdrop = backdrop,
                surfaceAlpha = 0.16f,
                blurDp = 12.dp,
                contentPadding = PaddingValues(horizontal = 13.dp, vertical = 7.dp)
            ) {
                Text(
                    text = when {
                        syncedLyrics.isNotEmpty() -> "Line synced · Tap to seek"
                        !plainLyrics.isNullOrBlank() -> "Unsynced · LRCLIB"
                        isLyricsLoading -> "Loading lyrics…"
                        else -> "No synced lyrics"
                    },
                    fontFamily = poppinsFamily,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.White.copy(alpha = 0.88f)
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LiquidGlassPlaybackButton(
                    icon = SimpIcons.Share,
                    contentDescription = "Share lyrics",
                    backdrop = backdrop,
                    size = 38.dp,
                    iconSize = 18.dp,
                    surfaceAlpha = 0.16f,
                    blurDp = 12.dp,
                    onClick = onOpenShareLyrics
                )
                LiquidGlassPlaybackButton(
                    icon = SimpIcons.OpenInFull,
                    contentDescription = "Fullscreen lyrics",
                    backdrop = backdrop,
                    size = 38.dp,
                    iconSize = 18.dp,
                    surfaceAlpha = 0.16f,
                    blurDp = 12.dp,
                    onClick = onOpenFullLyrics
                )
                if (syncedLyrics.isNotEmpty()) {
                    LiquidGlassCapsule(
                        backdrop = backdrop,
                        surfaceAlpha = if (showSyncControls || lyricsDisplayConfig.offsetMs != 0) 0.28f else 0.16f,
                        blurDp = 12.dp,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 9.dp),
                        onClick = { showSyncControls = !showSyncControls }
                    ) {
                        Icon(
                            imageVector = com.example.ecodot.ui.theme.SimpIcons.Timer,
                            contentDescription = "Lyrics sync offset",
                            tint = if (lyricsDisplayConfig.offsetMs != 0) accentColor else Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        if (lyricsDisplayConfig.offsetMs != 0) {
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = LyricsTimingMath.formatSignedOffsetMs(lyricsDisplayConfig.offsetMs),
                                color = Color.White,
                                fontFamily = com.example.ecodot.ui.theme.InterFontFamily,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
        AnimatedVisibility(
            visible = syncedLyrics.isNotEmpty() && showSyncControls,
            enter = expandVertically(tween(200)) + fadeIn(tween(180)),
            exit = shrinkVertically(tween(180)) + fadeOut(tween(140))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                LyricsOffsetControlBar(
                    offsetMs = lyricsDisplayConfig.offsetMs,
                    backdrop = backdrop,
                    onAdjustOffset = lyricsDisplayConfig.onAdjustOffset,
                    onResetOffset = lyricsDisplayConfig.onResetOffset
                )
            }
        }
    }
}

@Composable
private fun AppleMusicScrubberSection(
    positionProvider: () -> Long,
    duration: Long,
    isCrossfading: Boolean,
    isTrackAVideo: Boolean = false,
    autoMixState: AutoMixVisualState = AutoMixVisualState(),
    streamBadgeLabel: String?,
    onSeekTo: (Long) -> Unit,
    formatDuration: (Long) -> String
) {
    val safeDuration = duration.coerceAtLeast(1L)
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }
    val liveFraction by remember(safeDuration, positionProvider) {
        derivedStateOf {
            if (isScrubbing) scrubFraction else (positionProvider().toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
        }
    }
    val displaySec by remember(safeDuration, positionProvider) {
        derivedStateOf {
            val ms = if (isScrubbing) (scrubFraction * safeDuration).toLong() else positionProvider()
            (ms.coerceAtLeast(0L) / 1000L) * 1000L
        }
    }
    val remainingSec = (safeDuration - displaySec).coerceAtLeast(0L)
    val (_, shimmerSweep) = rememberCrossfadeVisuals(isCrossfading)

    Column(modifier = Modifier.fillMaxWidth()) {
        AppleMusicThinSlider(
            value = liveFraction,
            activeColor = Color.White,
            onValueChange = {
                isScrubbing = true
                scrubFraction = it
            },
            onValueChangeFinished = {
                onSeekTo((scrubFraction * safeDuration).toLong())
                isScrubbing = false
            }
        )

        Spacer(modifier = Modifier.height(4.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = formatDuration(displaySec),
                fontFamily = poppinsFamily,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                color = Color.White.copy(alpha = 0.65f)
            )

            Box(contentAlignment = Alignment.Center) {
                if (isCrossfading) {
                    CrossfadingShimmerLabel(
                        isCrossfading = true,
                        shimmerSweep = shimmerSweep,
                        label = resolveMixStatusLabel(autoMixState, isTrackAVideo),
                        fontSize = 11.5.sp
                    )
                } else if (!streamBadgeLabel.isNullOrBlank()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = SimpIcons.Headphones,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.60f),
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = streamBadgeLabel,
                            fontFamily = poppinsFamily,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color.White.copy(alpha = 0.68f),
                            maxLines = 1
                        )
                    }
                }
            }

            Text(
                text = "-${formatDuration(remainingSec)}",
                fontFamily = poppinsFamily,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                color = Color.White.copy(alpha = 0.65f)
            )
        }
    }
}

@Composable
private fun AppleMusicQueueBody(
    track: Track,
    queue: List<Track>,
    currentQueueIndex: Int,
    queueSourceTitle: String,
    isLiked: Boolean,
    shuffleMode: Boolean,
    repeatMode: Int,
    endlessMode: Boolean,
    bottomPaddingDp: Int,
    onToggleLike: () -> Unit,
    onOpenOptions: (Track) -> Unit,
    onOpenQueueItemOptions: ((Track, Int) -> Unit)? = null,
    onOpenArtist: () -> Unit,
    onOpenTrackInfo: () -> Unit,
    onOpenPlaylistPicker: () -> Unit,
    onToggleShuffle: () -> Unit,
    onToggleRepeat: () -> Unit,
    onToggleEndlessMode: () -> Unit,
    onSelectQueueIndex: (Int) -> Unit,
    onMoveQueueItem: (Int, Int) -> Unit,
    onRemoveQueueItem: (Int, Track) -> Unit,
    showCompactHeader: Boolean = true,
    backdrop: Backdrop? = null
) {
    val context = LocalContext.current
    val upcoming = remember(queue, currentQueueIndex) {
        if (currentQueueIndex in queue.indices) {
            queue.subList(currentQueueIndex + 1, queue.size)
        } else queue
    }

    val lyricsDisplayConfig = LocalLyricsDisplayConfig.current
    var showSyncControls by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .then(if (bottomPaddingDp > 0) Modifier.padding(bottom = (bottomPaddingDp + 8).dp) else Modifier)
    ) {
        if (showCompactHeader) {
            AppleMusicCompactTrackHeader(
                track = track,
                isLiked = isLiked,
                onToggleLike = onToggleLike,
                onOpenArtist = onOpenArtist,
                onOpenOptions = { onOpenOptions(track) }
            )
        }

        // 4 Frosted Capsule Pills: Info | Add to Playlist | Shuffle | Repeat
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            QueueActionChip(
                icon = SimpIcons.Info,
                active = false,
                backdrop = backdrop,
                modifier = Modifier.weight(1f),
                onClick = onOpenTrackInfo
            )
            QueueActionChip(
                icon = SimpIcons.PlaylistAdd,
                active = false,
                backdrop = backdrop,
                modifier = Modifier.weight(1f),
                onClick = onOpenPlaylistPicker
            )
            QueueActionChip(
                icon = SimpIcons.Shuffle,
                active = shuffleMode,
                backdrop = backdrop,
                modifier = Modifier.weight(1f),
                onClick = onToggleShuffle
            )
            QueueActionChip(
                icon = if (repeatMode == Player.REPEAT_MODE_ONE) SimpIcons.RepeatOne else SimpIcons.Repeat,
                active = repeatMode != Player.REPEAT_MODE_OFF,
                backdrop = backdrop,
                modifier = Modifier.weight(1f),
                onClick = onToggleRepeat
            )
        }

        // Now Playing / Playlist Name + Endless Queue Switch (Image 3 exact)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Now Playing",
                    fontFamily = InterFontFamily,
                    fontSize = 11.5.sp,
                    color = Color.White.copy(alpha = 0.70f)
                )
                Text(
                    text = queueSourceTitle.ifBlank { track.album.takeIf { it.isNotBlank() && it != "Unknown" } ?: "Up Next" },
                    fontFamily = poppinsFamily,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Endless queue",
                    fontFamily = InterFontFamily,
                    fontSize = 12.sp,
                    color = Color.White.copy(alpha = 0.78f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                val tokens = LocalEcoDotThemeTokens.current
                Switch(
                    checked = endlessMode,
                    onCheckedChange = { onToggleEndlessMode() },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = tokens.onAccent,
                        checkedTrackColor = tokens.accent.copy(alpha = 0.90f),
                        uncheckedThumbColor = Color(0xFF1E1A1A),
                        uncheckedTrackColor = Color.White.copy(alpha = 0.72f)
                    )
                )
            }
        }

        // Flush, swipe-to-remove & drag-to-reorder queue track rows sitting directly over the frosted mesh
        val listState = rememberLazyListState()
        val dragState = rememberQueueDragReorderState(itemCount = upcoming.size) { fromRel, toRel ->
            onMoveQueueItem(currentQueueIndex + 1 + fromRel, currentQueueIndex + 1 + toRel)
        }
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.weight(1f)
        ) {
            if (upcoming.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 36.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No upcoming tracks in queue",
                            fontFamily = poppinsFamily,
                            fontSize = 13.5.sp,
                            color = Color.White.copy(alpha = 0.60f)
                        )
                    }
                }
            } else {
                itemsIndexed(upcoming, key = { idx, t -> "${t.id}_$idx" }) { idx, qTrack ->
                    val absoluteIdx = currentQueueIndex + 1 + idx
                    val isDragged = dragState.isDragged(idx)
                    val animatedShift by animateFloatAsState(
                        targetValue = dragState.shiftAmountPx(idx),
                        animationSpec = tween(durationMillis = 180),
                        label = "am_queue_shift_$idx"
                    )
                    val dragScale by animateFloatAsState(
                        targetValue = if (isDragged) 1.02f else 1f,
                        animationSpec = tween(120),
                        label = "am_queue_scale_$idx"
                    )

                    QueueSwipeRemoveBox(
                        enabled = true,
                        isDragged = isDragged,
                        onRemove = { onRemoveQueueItem(absoluteIdx, qTrack) },
                        modifier = Modifier.animateItem()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .onSizeChanged { size -> dragState.updateItemHeight(size.height.toFloat()) }
                                .graphicsLayer {
                                    translationY = if (isDragged) dragState.dragAccumPx else animatedShift
                                    scaleX = dragScale
                                    scaleY = dragScale
                                }
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isDragged) Color.White.copy(alpha = 0.14f) else Color.Transparent)
                                .clickable { onSelectQueueIndex(absoluteIdx) }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(YouTubeParser.getHighResUrl(qTrack.albumArtUri, isWide = false) ?: qTrack.albumArtUri)
                                    .size(160, 160)
                                    .crossfade(true)
                                    .build(),
                                contentDescription = qTrack.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(8.dp))
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = qTrack.title,
                                    fontFamily = InterFontFamily,
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = qTrack.artist,
                                    fontFamily = InterFontFamily,
                                    fontSize = 12.sp,
                                    color = Color.White.copy(alpha = 0.68f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = { onOpenQueueItemOptions?.invoke(qTrack, absoluteIdx) ?: onOpenOptions(qTrack) },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = SimpIcons.MoreVert,
                                    contentDescription = "Track options",
                                    tint = Color.White.copy(alpha = 0.85f),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Icon(
                                imageVector = SimpIcons.DragHandle,
                                contentDescription = "Drag to reorder",
                                tint = Color.White.copy(alpha = if (isDragged) 0.95f else 0.45f),
                                modifier = Modifier
                                    .padding(start = 2.dp, end = 4.dp)
                                    .size(22.dp)
                                    .pointerInput(idx) {
                                        detectDragGestures(
                                            onDragStart = { dragState.onDragStart(idx) },
                                            onDragEnd = { dragState.onDragEnd() },
                                            onDragCancel = { dragState.onDragEnd() },
                                            onDrag = { change, dragAmount ->
                                                change.consume()
                                                dragState.onDrag(dragAmount.y)
                                            }
                                        )
                                    }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QueueActionChip(
    icon: ImageVector,
    active: Boolean,
    backdrop: Backdrop? = null,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val tint by animateColorAsState(
        targetValue = if (active) Color(0xFF1A1414) else Color.White,
        label = "queueChipTint"
    )
    LiquidGlassCapsule(
        backdrop = backdrop,
        onClick = onClick,
        selected = active,
        surfaceAlpha = 0.14f,
        blurDp = 12.dp,
        refractionHeightDp = 10.dp,
        refractionAmountDp = 18.dp,
        contentPadding = PaddingValues(0.dp),
        modifier = modifier.height(40.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(20.dp)
        )
    }
}
