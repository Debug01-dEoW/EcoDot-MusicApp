package com.example.ecodot.ui.screens
import com.example.ecodot.ui.theme.SimpIcons
import com.example.ecodot.ui.theme.Add
import com.example.ecodot.ui.theme.ArrowBackIos
import com.example.ecodot.ui.theme.CameraAlt
import com.example.ecodot.ui.theme.ChevronRight
import com.example.ecodot.ui.theme.Close
import com.example.ecodot.ui.theme.Crop
import com.example.ecodot.ui.theme.DeleteOutline
import com.example.ecodot.ui.theme.Edit
import com.example.ecodot.ui.theme.Person
import com.example.ecodot.ui.theme.PhotoLibrary
import com.example.ecodot.ui.theme.Refresh
import com.example.ecodot.ui.theme.RotateRight
import com.example.ecodot.ui.theme.Settings
import com.example.ecodot.ui.theme.Verified
import com.example.ecodot.ui.theme.Headphones
import com.example.ecodot.ui.theme.Groups
import com.example.ecodot.ui.theme.History
import com.example.ecodot.ui.theme.Lock
import com.example.ecodot.ui.theme.MusicNote
import com.example.ecodot.ui.theme.Notifications
import com.example.ecodot.ui.theme.PlayArrow
import com.example.ecodot.ui.theme.Schedule
import com.example.ecodot.ui.theme.TrendingUp
import com.example.ecodot.ui.theme.Tune
import com.example.ecodot.ui.theme.ZoomIn
import com.example.ecodot.ui.theme.ZoomOut
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.RectF
import android.media.ExifInterface
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.navigation.NavController
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.ecodot.domain.model.AuthMode
import com.example.ecodot.domain.model.DayPlayPoint
import com.example.ecodot.domain.model.ListeningRecapCalculator
import com.example.ecodot.domain.model.ListeningRecapStats
import com.example.ecodot.domain.model.ProfileInsightsCalculator
import com.example.ecodot.domain.model.RecapTopTrack
import com.example.ecodot.data.local.entities.Track
import com.example.ecodot.ui.components.AdaptiveCenteredBox
import com.example.ecodot.ui.components.LocalBottomContentPadding
import com.example.ecodot.ui.components.player.PlayerStyleMath
import com.example.ecodot.ui.theme.EcoDotAmbientBackdrop
import com.example.ecodot.ui.theme.InterFontFamily
import com.example.ecodot.ui.theme.LocalAestheticThemeSpec
import com.example.ecodot.ui.theme.LocalEcoDotThemeTokens
import com.example.ecodot.ui.theme.poppinsFamily
import com.example.ecodot.ui.viewmodel.MusicViewModel
import com.example.ecodot.util.AvatarCropMath
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.roundToInt

private val CURATED_PROFILE_GENRES = listOf(
    "Pop", "Lo-Fi", "Hip-Hop", "Indie", "Electronic", "Rock",
    "R&B", "Jazz", "Bollywood", "Phonk", "Classical", "Ambient"
)

private const val AVATAR_SOURCE_FILE = "profile_avatar_source.jpg"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    viewModel: MusicViewModel,
    navController: NavController,
    onEqualizerClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val userProfile by viewModel.userProfile.collectAsState()
    val mostPlayedTracks by viewModel.mostPlayed.collectAsState()
    val playbackHistory by viewModel.playbackHistory.collectAsState()
    val authSession by viewModel.authSessionState.collectAsState()
    val dynamicFeed by viewModel.dynamicFeedContext.collectAsState()
    val allPlaylists by viewModel.allPlaylists.collectAsState()
    val followedArtists by viewModel.followedArtists.collectAsState()
    val downloadedTrackIds by viewModel.downloadedTrackIds.collectAsState()
    val likedTracks by viewModel.likedTracks.collectAsState()

    var showEditProfile by remember { mutableStateOf(false) }
    var showPhotoActionSheet by remember { mutableStateOf(false) }
    var showResetProfileDialog by remember { mutableStateOf(false) }
    var pendingCropUri by remember { mutableStateOf<Uri?>(null) }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val cachedSource = withContext(Dispatchers.IO) {
                    copyUriToLocalSource(context, uri)
                }
                pendingCropUri = cachedSource ?: uri
            }
        }
    }

    val favoriteGenreList = remember(userProfile?.favoriteGenres) {
        PlayerStyleMath.parseFavoriteGenres(userProfile?.favoriteGenres.orEmpty())
    }
    val insights = remember(mostPlayedTracks, playbackHistory, favoriteGenreList) {
        ProfileInsightsCalculator.calculate(
            mostPlayedTracks = mostPlayedTracks,
            playbackHistory = playbackHistory,
            favoriteGenres = favoriteGenreList
        )
    }
    val recapStats = insights.recap
    // Never display the user's real name — show public @username only; real name stays private for verification.
    val visibleHandle = authSession.displayHandle
    val avatarInitialChar = visibleHandle.removePrefix("@").firstOrNull()?.uppercaseChar()
    val privateRealName = authSession.displayName.ifBlank { userProfile?.name.orEmpty() }
    val avatarUri = userProfile?.avatarUri ?: authSession.avatarUrl

    val openAdjustCurrentPhoto: () -> Unit = {
        val localSource = File(context.filesDir, AVATAR_SOURCE_FILE)
        when {
            localSource.exists() && localSource.length() > 0L -> pendingCropUri = Uri.fromFile(localSource)
            !avatarUri.isNullOrBlank() -> pendingCropUri = Uri.parse(avatarUri)
            else -> imagePicker.launch("image/*")
        }
    }

    val bottomPad = LocalBottomContentPadding.current
    val tokens = LocalEcoDotThemeTokens.current
    val haptic = LocalHapticFeedback.current
    val scrollState = rememberScrollState()
    val unreadNotif by viewModel.totalUnreadNotificationsCount.collectAsState()
    val topBarBgAlpha by animateFloatAsState(
        targetValue = (scrollState.value / 260f).coerceIn(0f, 0.92f),
        animationSpec = tween(160),
        label = "profileTopBarBg"
    )
    val avatarInteraction = remember { MutableInteractionSource() }
    val avatarPressed by avatarInteraction.collectIsPressedAsState()
    val avatarScale by animateFloatAsState(
        targetValue = if (avatarPressed) 0.94f else 1f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMedium),
        label = "profileAvatarScale"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(tokens.background)
    ) {
        EcoDotAmbientBackdrop(
            isPlaying = tokens.isPlaying,
            drawBaseBackground = false,
            modifier = Modifier.fillMaxSize()
        )

        // Immersive full-bleed hero aura blurred from the user's avatar (or theme accent)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(380.dp)
                .graphicsLayer {
                    translationY = -scrollState.value * 0.35f
                    alpha = (1f - scrollState.value / 560f).coerceIn(0f, 1f)
                }
        ) {
            if (!avatarUri.isNullOrBlank()) {
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(avatarUri)
                        .size(200, 200)
                        .crossfade(true)
                        .build(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .blur(62.dp)
                        .graphicsLayer { alpha = 0.42f }
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    tokens.accent.copy(alpha = 0.30f),
                                    tokens.coolGradient.copy(alpha = 0.14f),
                                    Color.Transparent
                                ),
                                radius = 780f
                            )
                        )
                )
            }
            // Seamless multi-stop melt straight into pure OLED background
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color.Black.copy(alpha = 0.32f),
                            0.42f to tokens.background.copy(alpha = 0.56f),
                            0.78f to tokens.background.copy(alpha = 0.92f),
                            1.0f to tokens.background
                        )
                    )
            )
        }

        // Scrollable Editorial Profile Body
        AdaptiveCenteredBox(
            maxWidth = 720.dp,
            modifier = Modifier
                .fillMaxSize()
                .displayCutoutPadding()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState)
                    .statusBarsPadding()
                    .padding(top = 56.dp, bottom = bottomPad + 28.dp),
                verticalArrangement = Arrangement.spacedBy(28.dp)
            ) {
                // ── 1. Hero Identity Section ────────────────────────────────
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(116.dp)
                            .graphicsLayer {
                                scaleX = avatarScale
                                scaleY = avatarScale
                            }
                            .clip(CircleShape)
                            .background(tokens.surfaceElevated)
                            .border(
                                width = 1.5.dp,
                                brush = Brush.linearGradient(
                                    listOf(
                                        Color.White.copy(alpha = 0.42f),
                                        tokens.accent.copy(alpha = 0.38f),
                                        Color.White.copy(alpha = 0.10f)
                                    )
                                ),
                                shape = CircleShape
                            )
                            .clickable(
                                interactionSource = avatarInteraction,
                                indication = null
                            ) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                if (!avatarUri.isNullOrBlank()) {
                                    showPhotoActionSheet = true
                                } else {
                                    imagePicker.launch("image/*")
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (!avatarUri.isNullOrBlank()) {
                            AsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(avatarUri)
                                    .size(360, 360)
                                    .crossfade(180)
                                    .build(),
                                contentDescription = "Profile picture",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else if (avatarInitialChar != null && avatarInitialChar.isLetterOrDigit()) {
                            Text(
                                text = avatarInitialChar.toString(),
                                fontFamily = poppinsFamily,
                                fontSize = 44.sp,
                                fontWeight = FontWeight.Bold,
                                color = tokens.textPrimary
                            )
                        } else {
                            Icon(
                                imageVector = SimpIcons.Person,
                                contentDescription = null,
                                tint = tokens.textSecondary,
                                modifier = Modifier.size(48.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = visibleHandle,
                            fontFamily = poppinsFamily,
                            fontSize = 27.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.5).sp,
                            color = tokens.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (authSession.mode == AuthMode.GOOGLE_VERIFIED) {
                            Spacer(modifier = Modifier.width(7.dp))
                            Icon(
                                imageVector = SimpIcons.Verified,
                                contentDescription = "Verified account",
                                tint = tokens.accent,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    // Single clean Spotify-style identity meta line
                    Text(
                        text = buildString {
                            if (recapStats.totalMinutesListened > 0) {
                                append(recapStats.formattedListeningTime)
                                append(" listened · ")
                            }
                            append("${recapStats.totalPlays} plays")
                            append(" · ")
                            append("${likedTracks.size} liked")
                        },
                        fontFamily = InterFontFamily,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Normal,
                        color = tokens.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    if (authSession.mode.isGuest) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Guest session · Cloud sync locked",
                            fontFamily = InterFontFamily,
                            fontSize = 12.sp,
                            color = tokens.accent
                        )
                    } else if (authSession.mode == AuthMode.GOOGLE_PENDING_SYNC) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Email verification pending",
                            fontFamily = InterFontFamily,
                            fontSize = 12.sp,
                            color = tokens.accent
                        )
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    // Primary high-contrast pill CTA
                    val primaryLabel = if (authSession.mode.isGoogleAccount) "Edit profile" else "Sign in to sync"
                    Button(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            if (authSession.mode.isGoogleAccount) showEditProfile = true else viewModel.openAuthGate()
                        },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = tokens.textPrimary,
                            contentColor = tokens.background
                        ),
                        contentPadding = PaddingValues(horizontal = 28.dp, vertical = 11.dp),
                        modifier = Modifier.height(42.dp)
                    ) {
                        Text(
                            text = primaryLabel,
                            fontFamily = InterFontFamily,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Spacer(modifier = Modifier.height(22.dp))

                    // Tactile circular tonal quick-action icons with crisp labels
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ProfileHeroAction(
                            icon = SimpIcons.Groups,
                            label = "Friends",
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                navController.navigate("friends_jam")
                            }
                        )
                        ProfileHeroAction(
                            icon = SimpIcons.TrendingUp,
                            label = "Stats",
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                navController.navigate("most_played")
                            }
                        )
                        ProfileHeroAction(
                            icon = SimpIcons.History,
                            label = "Recents",
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                navController.navigate("recents")
                            }
                        )
                        ProfileHeroAction(
                            icon = SimpIcons.Tune,
                            label = "Details",
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                navController.navigate("advanced_profile")
                            }
                        )
                    }
                }

                // ── 2. Top Artists Circular Carousel (Music-First!) ─────────
                if (insights.topArtists.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        ProfileSectionHeader(
                            title = "Top artists",
                            actionLabel = "See all",
                            onActionClick = { navController.navigate("most_played") },
                            modifier = Modifier.padding(horizontal = 20.dp)
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            items(insights.topArtists.take(12), key = { it.name }) { artist ->
                                Column(
                                    modifier = Modifier
                                        .width(86.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable {
                                            artist.artistId?.takeIf { it.isNotBlank() }?.let { aid ->
                                                navController.navigate("artist/$aid")
                                            }
                                        }
                                        .padding(vertical = 4.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    AsyncImage(
                                        model = ImageRequest.Builder(context)
                                            .data(artist.artworkUrl)
                                            .size(220, 220)
                                            .crossfade(true)
                                            .build(),
                                        contentDescription = artist.name,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(78.dp)
                                            .clip(CircleShape)
                                            .background(tokens.surfaceHighest)
                                    )
                                    Spacer(modifier = Modifier.height(9.dp))
                                    Text(
                                        text = artist.name,
                                        fontFamily = InterFontFamily,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = tokens.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${artist.playCount} plays",
                                        fontFamily = InterFontFamily,
                                        fontSize = 11.5.sp,
                                        color = tokens.textMuted,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }

                // ── 3. Most Played Tracks (Open, Spacious, No Dividers) ─────
                Column(
                    modifier = Modifier.padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ProfileSectionHeader(
                        title = "Most played",
                        actionLabel = if (insights.topTracks.isNotEmpty()) "See all" else null,
                        onActionClick = { navController.navigate("most_played") }
                    )
                    if (insights.topTracks.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            insights.topTracks.forEachIndexed { idx, row ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            viewModel.playTrack(row.track)
                                        }
                                        .padding(vertical = 7.dp, horizontal = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${idx + 1}",
                                        fontFamily = poppinsFamily,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (idx == 0) tokens.accent else tokens.textMuted,
                                        modifier = Modifier.width(24.dp)
                                    )
                                    AsyncImage(
                                        model = ImageRequest.Builder(context)
                                            .data(row.track.albumArtUri)
                                            .size(160, 160)
                                            .crossfade(true)
                                            .build(),
                                        contentDescription = row.track.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(54.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(tokens.surfaceHighest)
                                    )
                                    Spacer(modifier = Modifier.width(14.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = row.track.title,
                                            fontFamily = poppinsFamily,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = tokens.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = "${row.track.artist} · ${row.playCount} plays",
                                            fontFamily = InterFontFamily,
                                            fontSize = 12.5.sp,
                                            color = tokens.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Icon(
                                        imageVector = SimpIcons.PlayArrow,
                                        contentDescription = "Play",
                                        tint = tokens.textSecondary.copy(alpha = 0.72f),
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                        }
                    } else {
                        Text(
                            text = "Start playing songs on EcoDot — your top tracks and weekly rhythm will appear right here.",
                            fontFamily = InterFontFamily,
                            fontSize = 13.5.sp,
                            color = tokens.textSecondary,
                            lineHeight = 20.sp
                        )
                    }
                }

                // ── 4. This Week Activity (Slender Gradient Pill Chart) ─────
                Column(
                    modifier = Modifier.padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    val weekPlays = insights.last7Days.sumOf { it.playCount }
                    ProfileSectionHeader(
                        title = "This week",
                        metaRight = buildString {
                            append("$weekPlays plays")
                            if (insights.currentStreakDays > 0) {
                                append(" · ${insights.currentStreakDays}d streak")
                            }
                        }
                    )
                    SevenDayActivityChartCard(points = insights.last7Days)
                    Text(
                        text = buildString {
                            append(insights.peakWindowLabel)
                            append(" · Top vibe: ")
                            append(recapStats.topVibeLabel)
                            insights.topAlbumTitle?.let { alb ->
                                append(" · ")
                                append(alb)
                            }
                        },
                        fontFamily = InterFontFamily,
                        fontSize = 12.5.sp,
                        color = tokens.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // ── 5. Your Library Snapshot (Open Bold Counters) ───────────
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { navController.navigate("library") }
                        .padding(horizontal = 20.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    ProfileSectionHeader(
                        title = "Your library",
                        actionLabel = "Open",
                        onActionClick = { navController.navigate("library") }
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        ProfileLibraryCount("${likedTracks.size}", "Liked", Modifier.weight(1f))
                        ProfileLibraryCount("${allPlaylists.size}", "Playlists", Modifier.weight(1f))
                        ProfileLibraryCount("${followedArtists.size}", "Following", Modifier.weight(1f))
                        ProfileLibraryCount("${downloadedTrackIds.size}", "Offline", Modifier.weight(1f))
                    }
                }

                // ── 6. Your Tastes (Borderless Soft Tonal Pills) ────────────
                val displayTags = if (favoriteGenreList.isNotEmpty()) {
                    favoriteGenreList
                } else {
                    insights.topGenres.map { it.first }
                }
                if (displayTags.isNotEmpty() || authSession.mode.isGoogleAccount) {
                    Column(
                        modifier = Modifier.padding(horizontal = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ProfileSectionHeader(
                            title = if (favoriteGenreList.isNotEmpty()) "Your tastes" else "Detected tastes",
                            actionLabel = if (authSession.mode.isGoogleAccount) "Edit" else null,
                            onActionClick = { showEditProfile = true }
                        )
                        if (displayTags.isNotEmpty()) {
                            CenteredWrappingTags(
                                horizontalSpacing = 8.dp,
                                verticalSpacing = 8.dp,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                displayTags.forEach { tag ->
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(Color.White.copy(alpha = 0.08f))
                                            .clickable(enabled = authSession.mode.isGoogleAccount) {
                                                showEditProfile = true
                                            }
                                            .padding(horizontal = 14.dp, vertical = 7.dp)
                                    ) {
                                        Text(
                                            text = tag,
                                            fontFamily = InterFontFamily,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = tokens.textPrimary.copy(alpha = 0.90f)
                                        )
                                    }
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.07f))
                                    .clickable { showEditProfile = true }
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = SimpIcons.Add,
                                    contentDescription = null,
                                    tint = tokens.accent,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Pick favorite genres",
                                    fontFamily = InterFontFamily,
                                    fontSize = 13.sp,
                                    color = tokens.textPrimary
                                )
                            }
                        }
                    }
                }

                // Single soft divider separating music profile from quiet account settings
                HorizontalDivider(
                    color = Color.White.copy(alpha = 0.08f),
                    thickness = 0.75.dp,
                    modifier = Modifier.padding(horizontal = 20.dp)
                )

                // ── 7. Quiet, Organized Account Section ─────────────────────
                Column(
                    modifier = Modifier.padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "Account",
                        fontFamily = poppinsFamily,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        color = tokens.textPrimary,
                        modifier = Modifier.padding(bottom = 10.dp)
                    )

                    val cloudSyncSubtitle = when {
                        authSession.isCloudSyncing -> "Syncing your library…"
                        authSession.cloudSyncMessage.isNotBlank() -> authSession.cloudSyncMessage
                        authSession.mode.isGoogleAccount && authSession.lastCloudSyncMs > 0L -> {
                            val fmt = java.text.SimpleDateFormat("MMM d, HH:mm", java.util.Locale.getDefault())
                                .format(java.util.Date(authSession.lastCloudSyncMs))
                            "Last synced $fmt"
                        }
                        authSession.mode == AuthMode.GOOGLE_VERIFIED -> "Ready to sync"
                        authSession.mode == AuthMode.GOOGLE_PENDING_SYNC -> "Verify email for full security"
                        else -> "Locked for guest accounts"
                    }

                    ProfileAccountRow(
                        icon = SimpIcons.Refresh,
                        title = "Cloud sync",
                        subtitle = cloudSyncSubtitle,
                        trailingText = if (authSession.mode.isGoogleAccount) {
                            if (authSession.isCloudSyncing) "Syncing" else "Sync"
                        } else "Unlock",
                        onClick = {
                            if (authSession.mode.isGoogleAccount) {
                                if (!authSession.isCloudSyncing) {
                                    viewModel.syncCloudLibraryNow { msg ->
                                        android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_SHORT).show()
                                    }
                                }
                            } else {
                                viewModel.openAuthGate()
                            }
                        }
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = SimpIcons.Lock,
                            contentDescription = null,
                            tint = tokens.textSecondary,
                            modifier = Modifier.size(21.dp)
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                            Text(
                                text = "New-device verification",
                                fontFamily = InterFontFamily,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                                color = tokens.textPrimary
                            )
                            Text(
                                text = if (authSession.isDeviceTrusted) "Protected on this device" else "Extra check on new sign-ins",
                                fontFamily = InterFontFamily,
                                fontSize = 12.sp,
                                color = tokens.textMuted
                            )
                        }
                        Switch(
                            checked = authSession.twoFactorEmailEnabled,
                            onCheckedChange = { viewModel.setTwoFactorEmailEnabled(it) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.Black,
                                checkedTrackColor = tokens.accent
                            )
                        )
                    }

                    ProfileAccountRow(
                        icon = SimpIcons.Tune,
                        title = "Advanced profile",
                        subtitle = "Private name, country, city & pincode",
                        showChevron = true,
                        onClick = { navController.navigate("advanced_profile") }
                    )

                    if (authSession.mode == AuthMode.GOOGLE_PENDING_SYNC) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp, bottom = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            TextButton(onClick = {
                                viewModel.resendVerificationEmail { res ->
                                    val msg = res.getOrElse { it.localizedMessage ?: "Couldn't send right now." }
                                    android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_LONG).show()
                                }
                            }) {
                                Text("Resend verification", color = tokens.accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            }
                            TextButton(onClick = {
                                viewModel.refreshEmailVerificationStatus { res ->
                                    val msg = res.fold(
                                        onSuccess = { verified ->
                                            if (verified) "Email verified — Cloud Sync unlocked!" else "Not verified yet. Check Inbox & Spam."
                                        },
                                        onFailure = { it.localizedMessage ?: "Couldn't refresh status." }
                                    )
                                    android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_LONG).show()
                                }
                            }) {
                                Text("Refresh status", color = tokens.textPrimary, fontSize = 13.sp)
                            }
                        }
                    }

                    ProfileAccountRow(
                        icon = SimpIcons.Person,
                        title = if (authSession.mode.isGuest) "Sign in with Google" else "Manage account",
                        subtitle = authSession.maskedEmail.ifBlank { "Switch or manage your EcoDot account" },
                        showChevron = true,
                        onClick = { viewModel.openAuthGate() }
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Switch / Sign out",
                            fontFamily = InterFontFamily,
                            fontSize = 13.sp,
                            color = tokens.textSecondary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { viewModel.signOutToAuthGate() }
                                .padding(horizontal = 4.dp, vertical = 8.dp)
                        )
                        Text(
                            text = "ecodothelpdesk@gmail.com",
                            fontFamily = InterFontFamily,
                            fontSize = 12.sp,
                            color = tokens.textMuted,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    runCatching {
                                        context.startActivity(
                                            android.content.Intent(
                                                android.content.Intent.ACTION_SENDTO,
                                                Uri.parse("mailto:ecodothelpdesk@gmail.com")
                                            )
                                        )
                                    }
                                }
                                .padding(horizontal = 4.dp, vertical = 8.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Text(
                            text = "Reset local profile",
                            fontFamily = InterFontFamily,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color(0xFFE5534B).copy(alpha = 0.88f),
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { showResetProfileDialog = true }
                                .padding(horizontal = 4.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        }

        // Scroll-aware floating top bar over the hero wash
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(tokens.background.copy(alpha = topBarBgAlpha))
                .statusBarsPadding()
                .displayCutoutPadding()
        ) {
            AdaptiveCenteredBox(maxWidth = 720.dp, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(
                            imageVector = SimpIcons.ArrowBackIos,
                            contentDescription = "Back",
                            tint = tokens.textPrimary,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box {
                            IconButton(onClick = { navController.navigate("notifications") }) {
                                Icon(
                                    imageVector = SimpIcons.Notifications,
                                    contentDescription = "Notifications",
                                    tint = tokens.textPrimary.copy(alpha = 0.9f),
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                            if (unreadNotif > 0) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(top = 11.dp, end = 11.dp)
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(tokens.accent)
                                )
                            }
                        }
                        IconButton(onClick = { navController.navigate("settings") }) {
                            Icon(
                                imageVector = SimpIcons.Settings,
                                contentDescription = "Settings",
                                tint = tokens.textPrimary.copy(alpha = 0.9f),
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }
                }
            }
        }

        // Photo Action Menu when an avatar already exists
        if (showPhotoActionSheet) {
            ModalBottomSheet(
                onDismissRequest = { showPhotoActionSheet = false },
                containerColor = tokens.surfaceElevated,
                dragHandle = {
                    Box(
                        modifier = Modifier
                            .padding(vertical = 12.dp)
                            .width(36.dp)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(tokens.borderStrong)
                    )
                }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 28.dp)
                ) {
                    PhotoMenuRow(
                        icon = SimpIcons.Crop,
                        label = "Adjust picture",
                        onClick = {
                            showPhotoActionSheet = false
                            openAdjustCurrentPhoto()
                        }
                    )
                    HorizontalDivider(
                        color = tokens.borderSubtle,
                        thickness = 0.5.dp,
                        modifier = Modifier.padding(start = 52.dp)
                    )
                    PhotoMenuRow(
                        icon = SimpIcons.PhotoLibrary,
                        label = "Choose new photo",
                        onClick = {
                            showPhotoActionSheet = false
                            imagePicker.launch("image/*")
                        }
                    )
                    HorizontalDivider(
                        color = tokens.borderSubtle,
                        thickness = 0.5.dp,
                        modifier = Modifier.padding(start = 52.dp)
                    )
                    PhotoMenuRow(
                        icon = SimpIcons.DeleteOutline,
                        label = "Remove photo",
                        tint = Color(0xFFE5534B),
                        onClick = {
                            showPhotoActionSheet = false
                            deleteSavedAvatarFiles(context, includeSource = true)
                            viewModel.updateProfile(
                                name = privateRealName,
                                genres = userProfile?.favoriteGenres.orEmpty(),
                                avatarUrl = null,
                                isPro = userProfile?.isPro ?: true
                            )
                        }
                    )
                }
            }
        }

        // Interactive Circle Crop / Pan / Zoom Picture Adjuster
        pendingCropUri?.let { uriToCrop ->
            AdjustProfilePictureDialog(
                sourceUri = uriToCrop,
                onApply = { croppedFile ->
                    pendingCropUri = null
                    viewModel.updateProfile(
                        name = privateRealName,
                        genres = userProfile?.favoriteGenres.orEmpty(),
                        avatarUrl = Uri.fromFile(croppedFile).toString(),
                        isPro = userProfile?.isPro ?: true
                    )
                },
                onDismiss = { pendingCropUri = null }
            )
        }

        if (showEditProfile) {
            val cooldownDays = com.example.ecodot.domain.model.AuthValidation.usernameCooldownRemainingDays(
                lastChangedAtMs = authSession.usernameLastChangedAtMs,
                currentUsername = authSession.username
            )
            EditProfileSheet(
                currentUsername = authSession.username,
                usernameCooldownDaysLeft = cooldownDays,
                currentGenres = userProfile?.favoriteGenres ?: "",
                currentAvatarUri = avatarUri,
                currentIsPro = userProfile?.isPro ?: true,
                onPickAvatar = { imagePicker.launch("image/*") },
                onAdjustAvatar = openAdjustCurrentPhoto,
                onSave = { newUsername, genres, isPro ->
                    val normalized = com.example.ecodot.domain.model.AuthValidation.normalizeUsername(newUsername)
                    if (cooldownDays == 0 && normalized.isNotBlank() && normalized != authSession.username) {
                        viewModel.saveUsername(normalized) { res ->
                            val msg = res.fold(
                                onSuccess = { "Username updated to @$it" },
                                onFailure = { it.localizedMessage ?: "Couldn't update username." }
                            )
                            android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_SHORT).show()
                        }
                    }
                    // Keep privateRealName unchanged internally (never exposed on Profile UI).
                    viewModel.updateProfile(
                        name = privateRealName,
                        genres = genres,
                        avatarUrl = avatarUri,
                        isPro = isPro
                    )
                    showEditProfile = false
                },
                onDismiss = { showEditProfile = false }
            )
        }

        if (showResetProfileDialog) {
            AlertDialog(
                onDismissRequest = { showResetProfileDialog = false },
                title = {
                    Text(
                        text = "Reset profile?",
                        fontFamily = poppinsFamily,
                        fontWeight = FontWeight.SemiBold
                    )
                },
                text = {
                    Text(
                        text = "This restores your default profile name and clears your profile photo and favorite genres.",
                        fontFamily = InterFontFamily,
                        color = tokens.textSecondary
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            deleteSavedAvatarFiles(context, includeSource = true)
                            viewModel.updateProfile(privateRealName, "", null, false)
                            showResetProfileDialog = false
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE5534B))
                    ) {
                        Text("Reset", color = Color.White, fontWeight = FontWeight.SemiBold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showResetProfileDialog = false }) {
                        Text("Cancel", color = tokens.textSecondary)
                    }
                },
                containerColor = tokens.surfaceElevated,
                titleContentColor = tokens.textPrimary
            )
        }
    }
}

@Composable
private fun ListeningRecapCard(
    stats: ListeningRecapStats,
    accentColor: Color,
    onTrackClick: (Track) -> Unit,
    onExploreClick: () -> Unit
) {
    val context = LocalContext.current
    val tokens = LocalEcoDotThemeTokens.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "ECODOT RECAP",
                        fontFamily = InterFontFamily,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 1.1.sp,
                        color = accentColor.copy(alpha = 0.9f)
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Listening Recap",
                        fontFamily = poppinsFamily,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = tokens.textPrimary
                    )
                }

                if (stats.playsThisWeek > 0) {
                    Surface(
                        shape = CircleShape,
                        color = accentColor.copy(alpha = 0.14f),
                        border = BorderStroke(0.75.dp, accentColor.copy(alpha = 0.28f))
                    ) {
                        Text(
                            text = "${stats.playsThisWeek} this week",
                            fontFamily = InterFontFamily,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = accentColor,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            if (!stats.hasListeningData) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = tokens.surfaceElevated,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(accentColor.copy(alpha = 0.15f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = SimpIcons.Headphones,
                                contentDescription = null,
                                tint = accentColor,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Your listening story starts here",
                                fontFamily = InterFontFamily,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = tokens.textPrimary
                            )
                            Text(
                                text = "Play a few songs to track time listened, top artists, and repeats.",
                                fontFamily = InterFontFamily,
                                fontSize = 11.5.sp,
                                color = tokens.textSecondary,
                                lineHeight = 16.sp
                            )
                        }
                        Surface(
                            shape = CircleShape,
                            color = tokens.surfaceHighest,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable(onClick = onExploreClick)
                        ) {
                            Text(
                                text = "Explore",
                                fontFamily = InterFontFamily,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = tokens.textPrimary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    RecapStatTile(
                        icon = SimpIcons.Schedule,
                        accentColor = accentColor,
                        label = "Time listened",
                        value = stats.formattedListeningTime,
                        sublabel = "${stats.uniqueTracksCount} unique songs",
                        modifier = Modifier.weight(1f)
                    )
                    RecapStatTile(
                        icon = SimpIcons.Headphones,
                        accentColor = accentColor,
                        label = "Total plays",
                        value = stats.totalPlays.toString(),
                        sublabel = if (stats.uniqueArtistsCount > 0) {
                            "${stats.uniqueArtistsCount} artists · ${stats.topVibeLabel}"
                        } else {
                            stats.topVibeLabel
                        },
                        modifier = Modifier.weight(1f)
                    )
                }

                if (!stats.topArtist.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(15.dp),
                        color = tokens.surfaceElevated,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 13.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(accentColor.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = SimpIcons.TrendingUp,
                                    contentDescription = null,
                                    tint = accentColor,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Top Artist",
                                    fontFamily = InterFontFamily,
                                    fontSize = 10.5.sp,
                                    color = tokens.textSecondary
                                )
                                Text(
                                    text = stats.topArtist,
                                    fontFamily = InterFontFamily,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = tokens.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Surface(
                                shape = CircleShape,
                                color = tokens.surfaceHighest
                            ) {
                                Text(
                                    text = "${stats.topArtistPlays} plays",
                                    fontFamily = InterFontFamily,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = tokens.textPrimary.copy(alpha = 0.85f),
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }

                if (stats.topTracks.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Most repeated tracks",
                            fontFamily = InterFontFamily,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = tokens.textSecondary
                        )
                        stats.topTracks.forEachIndexed { index, entry ->
                            RecapTopTrackRow(
                                rank = index + 1,
                                entry = entry,
                                accentColor = accentColor,
                                context = context,
                                onClick = { onTrackClick(entry.track) }
                            )
                        }
                    }
                }
            }
        }
    }

@Composable
private fun RecapStatTile(
    icon: ImageVector,
    accentColor: Color,
    label: String,
    value: String,
    sublabel: String,
    modifier: Modifier = Modifier
) {
    val tokens = LocalEcoDotThemeTokens.current
    Column(
        modifier = modifier.padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = label,
                    fontFamily = InterFontFamily,
                    fontSize = 11.sp,
                    color = tokens.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = value,
                fontFamily = poppinsFamily,
                fontSize = 21.sp,
                fontWeight = FontWeight.SemiBold,
                color = tokens.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = sublabel,
                fontFamily = InterFontFamily,
                fontSize = 10.5.sp,
                color = tokens.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
}

@Composable
private fun RecapTopTrackRow(
    rank: Int,
    entry: RecapTopTrack,
    accentColor: Color,
    context: Context,
    onClick: () -> Unit
) {
    val track = entry.track
    val tokens = LocalEcoDotThemeTokens.current
    val artRequest = remember(track.albumArtUri) {
        track.albumArtUri?.takeIf { it.isNotBlank() }?.let { uri ->
            ImageRequest.Builder(context)
                .data(uri)
                .size(96, 96)
                .crossfade(140)
                .build()
        }
    }

    Surface(
        shape = RoundedCornerShape(13.dp),
        color = tokens.surfaceElevated.copy(alpha = 0.72f),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(13.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "#$rank",
                fontFamily = InterFontFamily,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (rank == 1) accentColor else tokens.textMuted,
                modifier = Modifier.width(22.dp)
            )
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(tokens.surfaceHighest),
                contentAlignment = Alignment.Center
            ) {
                if (artRequest != null) {
                    AsyncImage(
                        model = artRequest,
                        contentDescription = track.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = SimpIcons.MusicNote,
                        contentDescription = null,
                        tint = tokens.textMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    fontFamily = InterFontFamily,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = tokens.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = track.artist,
                    fontFamily = InterFontFamily,
                    fontSize = 11.sp,
                    color = tokens.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "${entry.playCount}×",
                    fontFamily = InterFontFamily,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = tokens.textSecondary
                )
                Icon(
                    imageVector = SimpIcons.PlayArrow,
                    contentDescription = "Play ${track.title}",
                    tint = tokens.textMuted,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun ProfileStatTile(
    value: String,
    label: String,
    modifier: Modifier = Modifier
) {
    val tokens = LocalEcoDotThemeTokens.current
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = value,
            fontFamily = poppinsFamily,
            fontSize = 19.sp,
            fontWeight = FontWeight.Bold,
            color = tokens.textPrimary,
            maxLines = 1
        )
        Text(
            text = label,
            fontFamily = InterFontFamily,
            fontSize = 11.5.sp,
            color = tokens.textMuted,
            maxLines = 1
        )
    }
}

@Composable
private fun ProfileVerticalHairline() {
    val tokens = LocalEcoDotThemeTokens.current
    Box(
        modifier = Modifier
            .width(0.6.dp)
            .height(28.dp)
            .background(tokens.borderSubtle)
    )
}

@Composable
private fun ProfileQuickLink(label: String, onClick: () -> Unit) {
    val tokens = LocalEcoDotThemeTokens.current
    Text(
        text = label,
        fontFamily = InterFontFamily,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        color = tokens.textPrimary.copy(alpha = 0.9f),
        modifier = Modifier
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    )
}

@Composable
private fun ProfileMicroStat(value: String, label: String) {
    val tokens = LocalEcoDotThemeTokens.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            fontFamily = poppinsFamily,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            color = tokens.textPrimary
        )
        Text(
            text = label,
            fontFamily = InterFontFamily,
            fontSize = 10.5.sp,
            color = tokens.textMuted
        )
    }
}

@Composable
private fun ProfileInfoRow(label: String, value: String) {
    val tokens = LocalEcoDotThemeTokens.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            fontFamily = InterFontFamily,
            fontSize = 12.5.sp,
            color = tokens.textSecondary
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = value,
            fontFamily = InterFontFamily,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Medium,
            color = tokens.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ProfileHeroAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    val tokens = LocalEcoDotThemeTokens.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.90f else 1f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium),
        label = "profileHeroActionScale"
    )
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.09f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tokens.textPrimary,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = label,
            fontFamily = InterFontFamily,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            color = tokens.textSecondary
        )
    }
}

@Composable
private fun ProfileSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    metaRight: String? = null,
    onActionClick: (() -> Unit)? = null
) {
    val tokens = LocalEcoDotThemeTokens.current
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            fontFamily = poppinsFamily,
            fontSize = 19.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.25).sp,
            color = tokens.textPrimary
        )
        when {
            actionLabel != null && onActionClick != null -> {
                Text(
                    text = actionLabel,
                    fontFamily = InterFontFamily,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = tokens.textSecondary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onActionClick)
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                )
            }
            metaRight != null -> {
                Text(
                    text = metaRight,
                    fontFamily = InterFontFamily,
                    fontSize = 12.5.sp,
                    color = tokens.textMuted
                )
            }
        }
    }
}

@Composable
private fun ProfileLibraryCount(
    value: String,
    label: String,
    modifier: Modifier = Modifier
) {
    val tokens = LocalEcoDotThemeTokens.current
    Column(modifier = modifier, horizontalAlignment = Alignment.Start) {
        Text(
            text = value,
            fontFamily = poppinsFamily,
            fontSize = 23.sp,
            fontWeight = FontWeight.Bold,
            color = tokens.textPrimary,
            maxLines = 1
        )
        Text(
            text = label,
            fontFamily = InterFontFamily,
            fontSize = 12.sp,
            color = tokens.textMuted,
            maxLines = 1
        )
    }
}

@Composable
private fun ProfileAccountRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    trailingText: String? = null,
    showChevron: Boolean = false,
    onClick: () -> Unit
) {
    val tokens = LocalEcoDotThemeTokens.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tokens.textSecondary,
            modifier = Modifier.size(21.dp)
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(
                text = title,
                fontFamily = InterFontFamily,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = tokens.textPrimary
            )
            Text(
                text = subtitle,
                fontFamily = InterFontFamily,
                fontSize = 12.sp,
                color = tokens.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        when {
            trailingText != null -> {
                Text(
                    text = trailingText,
                    fontFamily = InterFontFamily,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = tokens.accent
                )
            }
            showChevron -> {
                Icon(
                    imageVector = SimpIcons.ChevronRight,
                    contentDescription = null,
                    tint = tokens.textMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun SevenDayActivityChartCard(points: List<DayPlayPoint>) {
    val tokens = LocalEcoDotThemeTokens.current
    val maxCount = points.maxOfOrNull { it.playCount }?.coerceAtLeast(1) ?: 1
    var chartReady by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { chartReady = true }

    if (points.all { it.playCount == 0 }) {
        Text(
            text = "Play a few songs to light up your weekly chart.",
            fontFamily = InterFontFamily,
            fontSize = 13.sp,
            color = tokens.textMuted
        )
    } else {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(112.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.Bottom
        ) {
            points.forEach { p ->
                val targetFrac = if (p.playCount == 0) 0f else (p.playCount.toFloat() / maxCount.toFloat()).coerceIn(0.14f, 1f)
                val animFrac by animateFloatAsState(
                    targetValue = if (chartReady) targetFrac else 0f,
                    animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessLow),
                    label = "weekBar_${p.shortLabel}"
                )
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Bottom
                ) {
                    Text(
                        text = if (p.playCount > 0) "${p.playCount}" else "",
                        fontFamily = InterFontFamily,
                        fontSize = 10.5.sp,
                        fontWeight = if (p.isToday) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (p.isToday) tokens.accent else tokens.textMuted
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Box(
                        modifier = Modifier
                            .width(10.dp)
                            .height(66.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.07f)),
                        contentAlignment = Alignment.BottomCenter
                    ) {
                        if (animFrac > 0.01f) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height((66f * animFrac).dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (p.isToday) {
                                            Brush.verticalGradient(
                                                listOf(
                                                    tokens.accent,
                                                    tokens.accent.copy(alpha = 0.58f)
                                                )
                                            )
                                        } else {
                                            Brush.verticalGradient(
                                                listOf(
                                                    tokens.textPrimary.copy(alpha = 0.72f),
                                                    tokens.textPrimary.copy(alpha = 0.30f)
                                                )
                                            )
                                        }
                                    )
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = p.shortLabel.take(3),
                        fontFamily = InterFontFamily,
                        fontSize = 11.sp,
                        fontWeight = if (p.isToday) FontWeight.Bold else FontWeight.Medium,
                        color = if (p.isToday) tokens.textPrimary else tokens.textMuted
                    )
                }
            }
        }
    }
}

@Composable
private fun ProfilePillButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    val tokens = LocalEcoDotThemeTokens.current
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tokens.accent,
            modifier = Modifier.size(15.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            fontFamily = InterFontFamily,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = tokens.textPrimary
        )
    }
}

@Composable
private fun PhotoMenuRow(
    icon: ImageVector,
    label: String,
    tint: Color = Color.White,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint.copy(alpha = 0.85f),
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(14.dp))
        Text(
            text = label,
            fontFamily = InterFontFamily,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            color = tint
        )
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Interactive Circular Profile Picture Adjuster (Pan, Pinch-Zoom, Slider, Rotate)
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun AdjustProfilePictureDialog(
    sourceUri: Uri,
    onApply: (File) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var baseBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var loadError by remember { mutableStateOf(false) }
    var quarterTurns by remember { mutableIntStateOf(0) }
    var orientedBitmap by remember { mutableStateOf<Bitmap?>(null) }

    var zoom by remember { mutableFloatStateOf(1f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }
    var boxWidth by remember { mutableFloatStateOf(0f) }
    var boxHeight by remember { mutableFloatStateOf(0f) }
    var isSaving by remember { mutableStateOf(false) }

    LaunchedEffect(sourceUri) {
        loadError = false
        baseBitmap = null
        val decoded = withContext(Dispatchers.IO) {
            decodeOrientedBitmap(context, sourceUri, maxDimension = 1600)
        }
        if (decoded == null) {
            loadError = true
        } else {
            baseBitmap = decoded
        }
    }

    LaunchedEffect(baseBitmap, quarterTurns) {
        val base = baseBitmap ?: return@LaunchedEffect
        orientedBitmap = withContext(Dispatchers.Default) {
            rotateBitmapQuarterTurns(base, quarterTurns)
        }
    }

    val previewImage = remember(orientedBitmap) {
        orientedBitmap?.asImageBitmap()
    }
    val tokens = LocalEcoDotThemeTokens.current

    Dialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(tokens.background)
                .statusBarsPadding()
                .padding(bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(enabled = !isSaving, onClick = onDismiss) {
                    Icon(
                        imageVector = SimpIcons.Close,
                        contentDescription = "Cancel",
                        tint = Color.White
                    )
                }
                Text(
                    text = "Adjust picture",
                    fontFamily = poppinsFamily,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White
                )
                Button(
                    enabled = orientedBitmap != null && !isSaving,
                    onClick = {
                        val bmp = orientedBitmap ?: return@Button
                        if (boxWidth <= 0f || boxHeight <= 0f) return@Button
                        isSaving = true
                        scope.launch {
                            val file = withContext(Dispatchers.IO) {
                                saveCroppedAvatar(
                                    context = context,
                                    source = bmp,
                                    containerWidth = boxWidth,
                                    containerHeight = boxHeight,
                                    zoom = zoom,
                                    offsetX = panOffset.x,
                                    offsetY = panOffset.y
                                )
                            }
                            isSaving = false
                            if (file != null) {
                                onApply(file)
                            }
                        }
                    },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White)
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = Color.Black
                        )
                    } else {
                        Text(
                            text = "Apply",
                            fontFamily = poppinsFamily,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.Black
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.weight(0.5f))

            // Square Gesture Crop Viewport
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(tokens.surface)
                    .onSizeChanged { size ->
                        boxWidth = size.width.toFloat()
                        boxHeight = size.height.toFloat()
                    }
                    .pointerInput(orientedBitmap) {
                        detectTransformGestures { _, pan, gestureZoom, _ ->
                            val bmp = orientedBitmap ?: return@detectTransformGestures
                            val newZoom = (zoom * gestureZoom).coerceIn(
                                AvatarCropMath.MIN_ZOOM,
                                AvatarCropMath.MAX_ZOOM
                            )
                            val layout = AvatarCropMath.computeLayout(
                                sourceWidth = bmp.width,
                                sourceHeight = bmp.height,
                                containerWidth = size.width.toFloat(),
                                containerHeight = size.height.toFloat(),
                                zoom = newZoom,
                                offsetX = panOffset.x + pan.x,
                                offsetY = panOffset.y + pan.y
                            )
                            zoom = newZoom
                            panOffset = Offset(layout.clampedOffsetX, layout.clampedOffsetY)
                        }
                    }
                    .pointerInput(orientedBitmap) {
                        detectTapGestures(
                            onDoubleTap = {
                                if (zoom > 1.2f) {
                                    zoom = 1f
                                    panOffset = Offset.Zero
                                } else {
                                    zoom = 2.2f
                                }
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                when {
                    loadError -> {
                        Text(
                            text = "Unable to load selected photo",
                            fontFamily = poppinsFamily,
                            fontSize = 14.sp,
                            color = Color.White.copy(alpha = 0.6f)
                        )
                    }
                    previewImage == null || orientedBitmap == null -> {
                        CircularProgressIndicator(color = Color.White.copy(alpha = 0.8f))
                    }
                    else -> {
                        val bmp = orientedBitmap!!
                        Canvas(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                        ) {
                            val layout = AvatarCropMath.computeLayout(
                                sourceWidth = bmp.width,
                                sourceHeight = bmp.height,
                                containerWidth = size.width,
                                containerHeight = size.height,
                                zoom = zoom,
                                offsetX = panOffset.x,
                                offsetY = panOffset.y
                            )

                            drawImage(
                                image = previewImage,
                                dstOffset = IntOffset(
                                    layout.imageLeft.roundToInt(),
                                    layout.imageTop.roundToInt()
                                ),
                                dstSize = IntSize(
                                    layout.drawnWidth.roundToInt().coerceAtLeast(1),
                                    layout.drawnHeight.roundToInt().coerceAtLeast(1)
                                )
                            )

                            // Outer circular crop vignette mask
                            val fullPath = Path().apply {
                                addRect(Rect(0f, 0f, size.width, size.height))
                            }
                            val radius = layout.cropDiameter / 2f
                            val circlePath = Path().apply {
                                addOval(
                                    Rect(
                                        layout.centerX - radius,
                                        layout.centerY - radius,
                                        layout.centerX + radius,
                                        layout.centerY + radius
                                    )
                                )
                            }
                            val maskPath = Path().apply {
                                op(fullPath, circlePath, PathOperation.Difference)
                            }
                            drawPath(maskPath, color = Color.Black.copy(alpha = 0.68f))

                            drawCircle(
                                color = Color.White.copy(alpha = 0.8f),
                                radius = radius,
                                center = Offset(layout.centerX, layout.centerY),
                                style = Stroke(width = 1.5.dp.toPx())
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "Pinch or drag to reframe · Double-tap to zoom",
                fontFamily = poppinsFamily,
                fontSize = 12.sp,
                color = Color.White.copy(alpha = 0.5f)
            )

            Spacer(modifier = Modifier.weight(0.5f))

            // Single-handed Zoom Slider & Rotate/Reset controls
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            val bmp = orientedBitmap ?: return@IconButton
                            val newZoom = (zoom - 0.35f).coerceIn(
                                AvatarCropMath.MIN_ZOOM,
                                AvatarCropMath.MAX_ZOOM
                            )
                            val layout = AvatarCropMath.computeLayout(
                                bmp.width, bmp.height, boxWidth, boxHeight,
                                newZoom, panOffset.x, panOffset.y
                            )
                            zoom = newZoom
                            panOffset = Offset(layout.clampedOffsetX, layout.clampedOffsetY)
                        }
                    ) {
                        Icon(
                            imageVector = SimpIcons.ZoomOut,
                            contentDescription = "Zoom out",
                            tint = Color.White.copy(alpha = 0.72f),
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Slider(
                        value = zoom,
                        onValueChange = { nextZoom ->
                            val bmp = orientedBitmap
                            if (bmp != null && boxWidth > 0f) {
                                val layout = AvatarCropMath.computeLayout(
                                    bmp.width, bmp.height, boxWidth, boxHeight,
                                    nextZoom, panOffset.x, panOffset.y
                                )
                                panOffset = Offset(layout.clampedOffsetX, layout.clampedOffsetY)
                            }
                            zoom = nextZoom
                        },
                        valueRange = AvatarCropMath.MIN_ZOOM..AvatarCropMath.MAX_ZOOM,
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = Color.White,
                            inactiveTrackColor = Color.White.copy(alpha = 0.18f)
                        ),
                        modifier = Modifier.weight(1f)
                    )

                    IconButton(
                        onClick = {
                            val bmp = orientedBitmap ?: return@IconButton
                            val newZoom = (zoom + 0.35f).coerceIn(
                                AvatarCropMath.MIN_ZOOM,
                                AvatarCropMath.MAX_ZOOM
                            )
                            val layout = AvatarCropMath.computeLayout(
                                bmp.width, bmp.height, boxWidth, boxHeight,
                                newZoom, panOffset.x, panOffset.y
                            )
                            zoom = newZoom
                            panOffset = Offset(layout.clampedOffsetX, layout.clampedOffsetY)
                        }
                    ) {
                        Icon(
                            imageVector = SimpIcons.ZoomIn,
                            contentDescription = "Zoom in",
                            tint = Color.White.copy(alpha = 0.72f),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally)
                ) {
                    ProfilePillButton(
                        icon = SimpIcons.RotateRight,
                        label = "Rotate 90°",
                        onClick = {
                            quarterTurns = (quarterTurns + 1) % 4
                            panOffset = Offset.Zero
                        }
                    )
                    ProfilePillButton(
                        icon = SimpIcons.Refresh,
                        label = "Reset",
                        onClick = {
                            zoom = 1f
                            panOffset = Offset.Zero
                            quarterTurns = 0
                        }
                    )
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Edit Profile Bottom Sheet
// ─────────────────────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditProfileSheet(
    currentUsername: String,
    usernameCooldownDaysLeft: Int = 0,
    currentGenres: String,
    currentAvatarUri: String?,
    currentIsPro: Boolean,
    onPickAvatar: () -> Unit,
    onAdjustAvatar: () -> Unit,
    onSave: (username: String, genres: String, isPro: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var username by remember(currentUsername) { mutableStateOf(currentUsername) }
    var usernameError by remember { mutableStateOf<String?>(null) }
    val selectedGenres = remember {
        mutableStateListOf<String>().apply {
            addAll(PlayerStyleMath.parseFavoriteGenres(currentGenres))
        }
    }
    var customGenreInput by remember { mutableStateOf("") }
    var isPro by remember { mutableStateOf(currentIsPro) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val tokens = LocalEcoDotThemeTokens.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = tokens.surfaceElevated,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(vertical = 12.dp)
                    .width(36.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(tokens.borderStrong)
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 22.dp)
                .padding(bottom = 32.dp)
        ) {
            Text(
                text = "Edit profile",
                fontFamily = poppinsFamily,
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
                color = tokens.textPrimary
            )
            Spacer(modifier = Modifier.height(14.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(tokens.surfaceHighest)
                        .clickable {
                            if (!currentAvatarUri.isNullOrBlank()) onAdjustAvatar() else onPickAvatar()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (!currentAvatarUri.isNullOrBlank()) {
                        AsyncImage(
                            model = currentAvatarUri,
                            contentDescription = "Avatar",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(SimpIcons.Person, contentDescription = null, tint = Color.White.copy(alpha = 0.78f))
                    }
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column {
                    Text(
                        text = "Profile photo",
                        fontFamily = poppinsFamily,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = "Choose photo",
                            fontFamily = poppinsFamily,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color.White.copy(alpha = 0.76f),
                            modifier = Modifier.clickable(onClick = onPickAvatar)
                        )
                        if (!currentAvatarUri.isNullOrBlank()) {
                            Text(
                                text = "Adjust picture",
                                fontFamily = poppinsFamily,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color.White.copy(alpha = 0.76f),
                                modifier = Modifier.clickable(onClick = onAdjustAvatar)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            OutlinedTextField(
                value = username,
                onValueChange = {
                    if (usernameCooldownDaysLeft == 0) {
                        username = com.example.ecodot.domain.model.AuthValidation.filterUsernameInput(it)
                        usernameError = null
                    }
                },
                enabled = usernameCooldownDaysLeft == 0,
                label = { Text("Username", fontFamily = poppinsFamily) },
                prefix = { Text("@", color = Color.White.copy(alpha = 0.7f)) },
                supportingText = {
                    Text(
                        text = when {
                            usernameError != null -> usernameError.orEmpty()
                            usernameCooldownDaysLeft > 0 ->
                                "Locked · You can change your username again in $usernameCooldownDaysLeft ${if (usernameCooldownDaysLeft == 1) "day" else "days"} (once every 2 weeks)."
                            else -> "Can be changed once every 2 weeks. Your real name stays private."
                        },
                        fontFamily = InterFontFamily,
                        fontSize = 11.sp,
                        color = when {
                            usernameError != null -> Color(0xFFFF6B6B)
                            usernameCooldownDaysLeft > 0 -> Color(0xFFFFB74D)
                            else -> Color.White.copy(alpha = 0.52f)
                        }
                    )
                },
                isError = usernameError != null,
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color.White.copy(alpha = 0.55f),
                    unfocusedBorderColor = Color.White.copy(alpha = 0.16f),
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedLabelColor = Color.White.copy(alpha = 0.78f),
                    unfocusedLabelColor = Color.White.copy(alpha = 0.55f)
                ),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "Favorite genres",
                fontFamily = poppinsFamily,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White
            )
            Spacer(modifier = Modifier.height(8.dp))

            val allDisplayGenres = remember(selectedGenres.toList()) {
                (CURATED_PROFILE_GENRES + selectedGenres).distinctBy { it.lowercase() }
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                allDisplayGenres.chunked(3).forEach { rowGenres ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        rowGenres.forEach { genre ->
                            val isSelected = selectedGenres.any { it.equals(genre, ignoreCase = true) }
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    if (isSelected) {
                                        selectedGenres.removeAll { it.equals(genre, ignoreCase = true) }
                                    } else {
                                        selectedGenres.add(genre)
                                    }
                                },
                                label = {
                                    Text(
                                        text = genre,
                                        fontFamily = poppinsFamily,
                                        fontSize = 11.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = tokens.accent,
                                    selectedLabelColor = tokens.onAccent,
                                    containerColor = tokens.surface,
                                    labelColor = tokens.textPrimary.copy(alpha = 0.78f)
                                ),
                                border = null,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        repeat(3 - rowGenres.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            val commitCustomGenre = {
                val trimmed = customGenreInput.trim().replace(Regex("\\s+"), " ")
                if (trimmed.isNotEmpty() && selectedGenres.none { it.equals(trimmed, ignoreCase = true) }) {
                    selectedGenres.add(trimmed)
                }
                customGenreInput = ""
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = customGenreInput,
                    onValueChange = { customGenreInput = it },
                    placeholder = { Text("Add custom genre...", fontSize = 12.5.sp) },
                    singleLine = true,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                        imeAction = androidx.compose.ui.text.input.ImeAction.Done
                    ),
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(
                        onDone = { commitCustomGenre() }
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color.White.copy(alpha = 0.55f),
                        unfocusedBorderColor = Color.White.copy(alpha = 0.14f),
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White
                    ),
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                TextButton(onClick = commitCustomGenre) {
                    Text("Add", color = Color.White, fontWeight = FontWeight.SemiBold)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Verified listener badge",
                        fontFamily = poppinsFamily,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                    Text(
                        text = "Show verified checkmark beside your name",
                        fontFamily = poppinsFamily,
                        fontSize = 11.5.sp,
                        color = Color.White.copy(alpha = 0.52f)
                    )
                }
                Switch(
                    checked = isPro,
                    onCheckedChange = { isPro = it },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.Black,
                        checkedTrackColor = Color.White
                    )
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            Button(
                onClick = {
                    val trimmed = com.example.ecodot.domain.model.AuthValidation.normalizeUsername(username)
                    if (trimmed.isNotBlank() && !com.example.ecodot.domain.model.AuthValidation.isValidUsername(trimmed)) {
                        usernameError = "3–24 chars: letters, numbers & '_' (no symbols or trailing '_')"
                        return@Button
                    }
                    onSave(
                        trimmed,
                        selectedGenres.joinToString(", "),
                        isPro
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = tokens.accent),
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
            ) {
                Text(
                    text = "Save",
                    fontFamily = InterFontFamily,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = tokens.onAccent
                )
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Bitmap Loading, Orientation & Cropping Helpers
// ─────────────────────────────────────────────────────────────────────────────

private fun copyUriToLocalSource(context: Context, uri: Uri): Uri? {
    return runCatching {
        val bitmap = decodeOrientedBitmap(context, uri, maxDimension = 1600) ?: return null
        val destFile = File(context.filesDir, AVATAR_SOURCE_FILE)
        FileOutputStream(destFile).use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
        }
        Uri.fromFile(destFile)
    }.getOrNull()
}

private fun deleteSavedAvatarFiles(context: Context, includeSource: Boolean) {
    context.filesDir.listFiles { file ->
        file.isFile && (
            (file.name.startsWith("user_avatar") && file.name.endsWith(".jpg")) ||
                (includeSource && file.name == AVATAR_SOURCE_FILE)
            )
    }?.forEach { file ->
        runCatching { file.delete() }
    }
}

private fun decodeOrientedBitmap(context: Context, uri: Uri, maxDimension: Int): Bitmap? {
    return runCatching {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        openUriStream(context, uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
        }
        val rawW = boundsOpts.outWidth
        val rawH = boundsOpts.outHeight
        if (rawW <= 0 || rawH <= 0) return null

        var sampleSize = 1
        while ((rawW / sampleSize) > maxDimension || (rawH / sampleSize) > maxDimension) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val sampled = openUriStream(context, uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: return null

        val orientation = openUriStream(context, uri)?.use { stream ->
            ExifInterface(stream).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        } ?: ExifInterface.ORIENTATION_NORMAL

        val matrix = Matrix().apply {
            when (orientation) {
                ExifInterface.ORIENTATION_ROTATE_90 -> postRotate(90f)
                ExifInterface.ORIENTATION_ROTATE_180 -> postRotate(180f)
                ExifInterface.ORIENTATION_ROTATE_270 -> postRotate(270f)
                ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> postScale(-1f, 1f)
                ExifInterface.ORIENTATION_FLIP_VERTICAL -> postScale(1f, -1f)
                ExifInterface.ORIENTATION_TRANSPOSE -> {
                    postRotate(90f)
                    postScale(-1f, 1f)
                }
                ExifInterface.ORIENTATION_TRANSVERSE -> {
                    postRotate(270f)
                    postScale(-1f, 1f)
                }
            }
        }
        if (matrix.isIdentity) sampled
        else Bitmap.createBitmap(sampled, 0, 0, sampled.width, sampled.height, matrix, true)
    }.getOrNull()
}

private fun openUriStream(context: Context, uri: Uri) =
    if (uri.scheme == "file") {
        uri.path?.let { File(it).takeIf(File::exists)?.inputStream() }
    } else {
        context.contentResolver.openInputStream(uri)
    }

private fun rotateBitmapQuarterTurns(source: Bitmap, quarterTurns: Int): Bitmap {
    val turns = ((quarterTurns % 4) + 4) % 4
    if (turns == 0) return source
    val matrix = Matrix().apply { postRotate(turns * 90f) }
    return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
}

private fun saveCroppedAvatar(
    context: Context,
    source: Bitmap,
    containerWidth: Float,
    containerHeight: Float,
    zoom: Float,
    offsetX: Float,
    offsetY: Float,
    outputSizePx: Int = 512
): File? {
    return runCatching {
        val cropRect = AvatarCropMath.computeSourceCropRect(
            sourceWidth = source.width,
            sourceHeight = source.height,
            containerWidth = containerWidth,
            containerHeight = containerHeight,
            zoom = zoom,
            offsetX = offsetX,
            offsetY = offsetY
        )
        val outBitmap = Bitmap.createBitmap(outputSizePx, outputSizePx, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(outBitmap)
        val srcRect = android.graphics.Rect(
            cropRect.left.roundToInt().coerceIn(0, source.width - 1),
            cropRect.top.roundToInt().coerceIn(0, source.height - 1),
            (cropRect.left + cropRect.size).roundToInt().coerceIn(1, source.width),
            (cropRect.top + cropRect.size).roundToInt().coerceIn(1, source.height)
        )
        val dstRect = RectF(0f, 0f, outputSizePx.toFloat(), outputSizePx.toFloat())
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(source, srcRect, dstRect, paint)

        deleteSavedAvatarFiles(context, includeSource = false)
        val outFile = File(context.filesDir, "user_avatar_${System.currentTimeMillis()}.jpg")
        FileOutputStream(outFile).use { stream ->
            outBitmap.compress(Bitmap.CompressFormat.JPEG, 92, stream)
        }
        outFile
    }.getOrNull()
}

/**
 * Custom centering flow layout for profile genre pills; avoids runtime
 * Compose foundation-layout FlowRow overload incompatibilities.
 */
@Composable
private fun CenteredWrappingTags(
    modifier: Modifier = Modifier,
    horizontalSpacing: androidx.compose.ui.unit.Dp = 8.dp,
    verticalSpacing: androidx.compose.ui.unit.Dp = 8.dp,
    content: @Composable () -> Unit
) {
    androidx.compose.ui.layout.Layout(
        content = content,
        modifier = modifier
    ) { measurables, constraints ->
        val hGapPx = horizontalSpacing.roundToPx()
        val vGapPx = verticalSpacing.roundToPx()
        val maxWidth = constraints.maxWidth
        val childConstraints = constraints.copy(minWidth = 0, minHeight = 0)

        val rows = mutableListOf<MutableList<androidx.compose.ui.layout.Placeable>>()
        val rowWidths = mutableListOf<Int>()
        val rowHeights = mutableListOf<Int>()

        var currentRow = mutableListOf<androidx.compose.ui.layout.Placeable>()
        var currentWidth = 0
        var currentHeight = 0

        measurables.forEach { measurable ->
            val placeable = measurable.measure(childConstraints)
            val neededWidth = if (currentRow.isEmpty()) placeable.width else currentWidth + hGapPx + placeable.width
            if (currentRow.isNotEmpty() && maxWidth != androidx.compose.ui.unit.Constraints.Infinity && neededWidth > maxWidth) {
                rows.add(currentRow)
                rowWidths.add(currentWidth)
                rowHeights.add(currentHeight)
                currentRow = mutableListOf(placeable)
                currentWidth = placeable.width
                currentHeight = placeable.height
            } else {
                currentRow.add(placeable)
                currentWidth = neededWidth
                currentHeight = currentHeight.coerceAtLeast(placeable.height)
            }
        }
        if (currentRow.isNotEmpty()) {
            rows.add(currentRow)
            rowWidths.add(currentWidth)
            rowHeights.add(currentHeight)
        }

        val contentWidth = (rowWidths.maxOrNull() ?: 0).coerceIn(constraints.minWidth, maxWidth)
        val totalHeight = (rowHeights.sum() + (rows.size - 1).coerceAtLeast(0) * vGapPx)
            .coerceIn(constraints.minHeight, constraints.maxHeight)
        val layoutWidth = if (constraints.hasBoundedWidth && maxWidth != androidx.compose.ui.unit.Constraints.Infinity) {
            maxWidth
        } else {
            contentWidth
        }

        layout(layoutWidth, totalHeight) {
            var y = 0
            rows.forEachIndexed { rowIdx, row ->
                val rowWidth = rowWidths[rowIdx]
                val rowHeight = rowHeights[rowIdx]
                var x = ((layoutWidth - rowWidth) / 2).coerceAtLeast(0)
                row.forEach { placeable ->
                    val itemY = y + (rowHeight - placeable.height) / 2
                    placeable.placeRelative(x, itemY)
                    x += placeable.width + hGapPx
                }
                y += rowHeight + vGapPx
            }
        }
    }
}
