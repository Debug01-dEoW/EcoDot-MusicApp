package com.example.ecodot.ui.screens
import com.example.ecodot.ui.theme.SimpIcons
import com.example.ecodot.ui.theme.ArrowBackIos

import android.content.Intent
import android.media.audiofx.AudioEffect
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.MarqueeAnimationMode
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ecodot.data.local.prefs.AppLogoStyle
import com.example.ecodot.data.local.prefs.AudioQuality
import com.example.ecodot.data.local.prefs.PlayerStyle
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import com.example.ecodot.data.local.prefs.SponsorBlockCategory
import com.example.ecodot.data.local.prefs.ThemeColorSource
import com.example.ecodot.data.local.prefs.ThemeMode
import com.example.ecodot.data.local.prefs.VideoQuality
import com.example.ecodot.util.AppIconManager
import com.example.ecodot.data.backup.BackupSchedule
import com.example.ecodot.data.backup.RestoreMode
import com.example.ecodot.ui.components.AdaptiveCenteredBox
import com.example.ecodot.ui.components.AppLogsBottomSheet
import com.example.ecodot.ui.components.LocalBottomContentPadding
import com.example.ecodot.ui.components.player.LyricsTimingMath
import com.example.ecodot.ui.components.player.SpeedPitchBottomSheet
import com.example.ecodot.util.EcoDotAppLogger
import com.example.ecodot.util.RomanizationLanguage
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.example.ecodot.ui.components.AmbientThemeGlow
import com.example.ecodot.ui.components.SettingGroup
import com.example.ecodot.ui.components.SettingItem
import com.example.ecodot.ui.theme.AestheticThemeCatalog
import com.example.ecodot.ui.theme.AestheticThemeSpec
import com.example.ecodot.ui.theme.Check
import com.example.ecodot.ui.viewmodel.MusicViewModel
import com.example.ecodot.util.UpdateStatus
import dev.chrisbanes.haze.HazeDefaults
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class RadioOption<T>(val value: T, val label: String)

private sealed interface SettingsModal {
    data class SingleChoice(
        val title: String,
        val options: List<RadioOption<Any>>,
        val selectedValue: Any,
        val onConfirm: (Any) -> Unit
    ) : SettingsModal

    data class MultiChoice(
        val title: String,
        val options: List<RadioOption<String>>,
        val selectedValues: Set<String>,
        val onConfirm: (Set<String>) -> Unit
    ) : SettingsModal

    data class Confirm(
        val title: String,
        val message: String,
        val confirmLabel: String,
        val onConfirm: () -> Unit
    ) : SettingsModal
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: MusicViewModel,
    onBack: () -> Unit,
    onEqualizerClick: () -> Unit,
    onImportSpotifyClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current

    // Settings state flows
    val themeMode by viewModel.themeMode.collectAsState()
    val themeColorSource by viewModel.themeColorSource.collectAsState()
    val dominantColor by viewModel.dominantColor.collectAsState()
    val albumAccentColor by viewModel.accentColor.collectAsState()
    val playerStyle by viewModel.playerStyle.collectAsState()
    val isLiquidGlassOn by viewModel.liquidGlassEnabled.collectAsState()
    val liquidGlassTint by viewModel.liquidGlassTint.collectAsState()
    val winterSnowEnabled by viewModel.winterSnowEnabled.collectAsState()
    val appLogoStyle by viewModel.appLogoStyle.collectAsState()

    val normalizeVolume by viewModel.normalizeVolume.collectAsState()
    val skipSilent by viewModel.skipSilent.collectAsState()
    val eqEnabled by viewModel.eqEnabled.collectAsState()
    val selectedEqPreset by viewModel.selectedEqPreset.collectAsState()

    val audioQuality by viewModel.audioQuality.collectAsState()
    val videoQuality by viewModel.videoQuality.collectAsState()
    val audioDownloadQuality by viewModel.audioDownloadQuality.collectAsState()
    val videoDownloadQuality by viewModel.videoDownloadQuality.collectAsState()
    val downloadMusicVideos by viewModel.downloadMusicVideos.collectAsState()
    val offlineMode by viewModel.offlineMode.collectAsState()
    val appleAutoMixEnabled by viewModel.appleAutoMixEnabled.collectAsState()
    val crossfadeEnabled by viewModel.crossfadeEnabled.collectAsState()
    val crossfadeDuration by viewModel.crossfadeDuration.collectAsState()
    val crossfadeDjMode by viewModel.crossfadeDjMode.collectAsState()
    val crossfadeSkipAlbum by viewModel.crossfadeSkipAlbum.collectAsState()
    val killServiceOnExit by viewModel.killServiceOnExit.collectAsState()

    val sponsorBlockEnabled by viewModel.sponsorBlockEnabled.collectAsState()
    val sponsorBlockCategories by viewModel.sponsorBlockCategories.collectAsState()

    val dataSaver by viewModel.dataSaver.collectAsState()
    val cacheLimitMb by viewModel.cacheLimitMb.collectAsState()
    val storageStats by viewModel.storageStats.collectAsState()

    val autoBackupSchedule by viewModel.autoBackupSchedule.collectAsState()
    val lastBackupSummary by viewModel.lastBackupSummary.collectAsState()
    val autoBackupFolderLabel by viewModel.autoBackupFolderLabel.collectAsState()
    val isBackupInProgress by viewModel.isBackupInProgress.collectAsState()
    val lyricsOffsetMs by viewModel.lyricsOffsetMs.collectAsState()
    val lyricsStyle by viewModel.lyricsStyle.collectAsState()
    val lyricsProvider by viewModel.lyricsProvider.collectAsState()
    val lyricsRomanizationEnabled by viewModel.lyricsRomanizationEnabled.collectAsState()
    val lyricsRomanizationLanguages by viewModel.lyricsRomanizationLanguages.collectAsState()
    val playbackSpeed by viewModel.playbackSpeed.collectAsState()
    val playbackPitch by viewModel.playbackPitch.collectAsState()
    val appLogEntries by EcoDotAppLogger.entries.collectAsState()
    val lastCrashSummary by EcoDotAppLogger.lastCrashSummary.collectAsState()
    var showSpeedPitchSheet by remember { mutableStateOf(false) }
    var showLogsSheet by remember { mutableStateOf(false) }
    var showLyricsOffsetDialog by remember { mutableStateOf(false) }
    var showDeveloperSupportDialog by remember { mutableStateOf(false) }
    var pendingRestoreUri by remember { mutableStateOf<Uri?>(null) }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null) {
            viewModel.backupToUri(uri)
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            pendingRestoreUri = uri
        }
    }

    val selectBackupFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            viewModel.setAutoBackupFolderUri(uri)
            Toast.makeText(context, "Auto-backup folder connected", Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(Unit) {
        viewModel.updateCacheSize()
        viewModel.discoveredSafBackupUri.collect { foundUri ->
            pendingRestoreUri = foundUri
        }
    }

    val autoCheckUpdates by viewModel.autoCheckUpdates.collectAsState()
    val hasCompletedAppReview by viewModel.hasCompletedAppReview.collectAsState()
    val appReviewRating by viewModel.appReviewRating.collectAsState()
    val lastCheckTime by viewModel.lastUpdateCheckTime.collectAsState()
    val updateStatus by viewModel.updateStatus.collectAsState()
    val currentVersion = viewModel.appUpdateManager.currentVersionName
    var lastManualCheckTime by remember { mutableLongStateOf(0L) }

    val displayVersion = if (currentVersion.contains('v', ignoreCase = true)) currentVersion else "v$currentVersion"

    LaunchedEffect(updateStatus) {
        if (updateStatus is UpdateStatus.UpToDate && lastManualCheckTime > 0L) {
            Toast.makeText(context, "EcoDot is up to date ($displayVersion)", Toast.LENGTH_SHORT).show()
            lastManualCheckTime = 0L
        }
    }

    var activeModal by remember { mutableStateOf<SettingsModal?>(null) }
    var showThemeMenuDialog by rememberSaveable { mutableStateOf(false) }

    val settingListState = rememberLazyListState()

    val showPinnedBar by remember {
        derivedStateOf {
            settingListState.firstVisibleItemIndex > 0 ||
                settingListState.firstVisibleItemScrollOffset > 16
        }
    }

    val listSidePadding = 16.dp
    val pageBackground = MaterialTheme.colorScheme.background
    val availableThemes = remember { AestheticThemeCatalog.availableSources() }
    val activeThemeSpec = remember(themeColorSource, albumAccentColor, dominantColor) {
        AestheticThemeCatalog.resolve(
            source = themeColorSource,
            albumDominant = dominantColor,
            albumAccent = albumAccentColor
        )
    }
    val bottomPad = LocalBottomContentPadding.current

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(pageBackground)
    ) {
        // Clean SimpMusic smooth linear ambient top wash dissolving into solid dark background (zero glass)
        AmbientThemeGlow(
            tint = activeThemeSpec.dominantGlowColor,
            pageBackground = pageBackground,
            modifier = Modifier.graphicsLayer {
                translationY = if (settingListState.firstVisibleItemIndex == 0) {
                    -settingListState.firstVisibleItemScrollOffset.toFloat()
                } else {
                    -size.height
                }
            }
        )

        AdaptiveCenteredBox(
            maxWidth = 820.dp,
            modifier = Modifier
                .fillMaxSize()
                .displayCutoutPadding()
        ) {
            LazyColumn(
                state = settingListState,
                contentPadding = PaddingValues(
                    top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding(),
                    bottom = maxOf(
                        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 40.dp,
                        bottomPad
                    )
                ),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = listSidePadding)
            ) {
            // ── TopBar + User Interface (folded into item 0 for seamless glow tracking) ──
            item(key = "user_interface") {
                Column {
                    SettingTopBar(
                        onBack = onBack,
                        windowInsets = WindowInsets(0),
                        modifier = Modifier
                            .layout { measurable, constraints ->
                                val bleed = listSidePadding.roundToPx()
                                val width = constraints.maxWidth + 2 * bleed
                                val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
                                layout(constraints.maxWidth, placeable.height) {
                                    placeable.place(-bleed, 0)
                                }
                            }
                            .graphicsLayer {
                                alpha = if (settingListState.firstVisibleItemIndex == 0) {
                                    (1f - settingListState.firstVisibleItemScrollOffset / 48f).coerceIn(0f, 1f)
                                } else {
                                    0f
                                }
                            }
                    )

                    SettingGroup(
                        title = "Support Developer"
                    ) {
                        SettingItem(
                            title = "Buy me Chai ☕",
                            subtitle = "Pay directly from your phone via UPI · ₹13 / ₹29 / ₹49 / ₹99",
                            onClick = { showDeveloperSupportDialog = true }
                        )
                    }

                    SettingGroup(
                        title = "User Interface"
                    ) {
                        SettingItem(
                            title = "Theme",
                            subtitle = themeMode.label,
                            onClick = {
                                activeModal = SettingsModal.SingleChoice(
                                    title = "Theme",
                                    options = ThemeMode.entries.map { RadioOption(it, it.label) },
                                    selectedValue = themeMode,
                                    onConfirm = { chosen ->
                                        viewModel.setThemeMode(chosen as ThemeMode)
                                    }
                                )
                            }
                        )

                        SettingItem(
                            title = "Now Playing style",
                            subtitle = playerStyleLabel(playerStyle),
                            onClick = {
                                activeModal = SettingsModal.SingleChoice(
                                    title = "Now Playing style",
                                    options = PlayerStyle.entries.map { RadioOption(it, playerStyleLabel(it)) },
                                    selectedValue = playerStyle,
                                    onConfirm = { chosen ->
                                        viewModel.setPlayerStyle(chosen as PlayerStyle)
                                    }
                                )
                            }
                        )

                        SettingItem(
                            title = "Theme color",
                            subtitle = activeThemeSpec.title,
                            onClick = { showThemeMenuDialog = true }
                        )

                        AppIconPickerRow(
                            selectedStyle = appLogoStyle,
                            accentColor = activeThemeSpec.accentColor,
                            tokens = com.example.ecodot.ui.theme.LocalEcoDotThemeTokens.current,
                            onSelectStyle = { style ->
                                if (style != appLogoStyle) {
                                    viewModel.setAppLogoStyle(style)
                                    Toast.makeText(
                                        context,
                                        "App icon updated to ${style.label}",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        )

                        SettingItem(
                            title = "Enable liquid glass",
                            subtitle = "Apply liquid glass effect on navbar, music bar, and settings capsule",
                            smallSubtitle = true,
                            switch = (isLiquidGlassOn to { viewModel.setLiquidGlassEnabled(it) })
                        )

                        androidx.compose.animation.AnimatedVisibility(visible = isLiquidGlassOn) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Liquid glass look",
                                        style = MaterialTheme.typography.bodyLarge.copy(
                                            fontWeight = FontWeight.Medium,
                                            fontSize = 15.sp
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "${com.example.ecodot.ui.components.liquidGlassTintLabel(liquidGlassTint)} · ${(liquidGlassTint * 100f).toInt()}%",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Slider(
                                    value = liquidGlassTint,
                                    onValueChange = { viewModel.setLiquidGlassTint(it) },
                                    valueRange = 0f..1f,
                                    colors = SliderDefaults.colors(
                                        thumbColor = Color.White,
                                        activeTrackColor = MaterialTheme.colorScheme.primary,
                                        inactiveTrackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.22f)
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Clear",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "Tinted",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        SettingItem(
                            title = "Winter snowfall & snow caps",
                            subtitle = "Falling snow on Home & sculpted snow on music bar and navbar",
                            smallSubtitle = true,
                            switch = (winterSnowEnabled to { viewModel.setWinterSnowEnabled(it) })
                        )
                    }
                }
            }

            // ── Audio ─────────────────────────────────────────────────────────────
            item(key = "audio") {
                SettingGroup(title = "Audio") {
                    SettingItem(
                        title = "Normalize volume",
                        subtitle = "Balance media loudness for a more consistent listening level",
                        switch = (normalizeVolume to { viewModel.setNormalizeVolume(it) })
                    )
                    SettingItem(
                        title = "Skip silent",
                        subtitle = "Automatically skip silent parts of tracks",
                        switch = (skipSilent to { viewModel.setSkipSilent(it) })
                    )
                    SettingItem(
                        title = "Equalizer & effects",
                        subtitle = if (eqEnabled) "Active · Preset: $selectedEqPreset" else "Off · 10-band EQ & 8,800+ AutoEq headphones",
                        onClick = onEqualizerClick
                    )
                    SettingItem(
                        title = "Open system equalizer",
                        subtitle = "Use your device's built-in audio equalizer panel",
                        onClick = {
                            try {
                                val intent = Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL).apply {
                                    putExtra(AudioEffect.EXTRA_PACKAGE_NAME, context.packageName)
                                    putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
                                }
                                context.startActivity(intent)
                            } catch (e: Exception) {
                                Toast.makeText(context, "No system equalizer found on this device", Toast.LENGTH_SHORT).show()
                            }
                        }
                    )
                }
            }

            // ── Playback (Online Streaming) ───────────────────────────────────────
            item(key = "playback") {
                SettingGroup(title = "Playback · Streaming") {
                    SettingItem(
                        title = "Streaming audio quality",
                        subtitle = audioQualityLabel(audioQuality),
                        onClick = {
                            activeModal = SettingsModal.SingleChoice(
                                title = "Streaming audio quality (Online)",
                                options = AudioQuality.entries.map { RadioOption(it, audioQualityLabel(it)) },
                                selectedValue = audioQuality,
                                onConfirm = { viewModel.setAudioQuality(it as AudioQuality) }
                            )
                        }
                    )
                    SettingItem(
                        title = "Streaming video quality",
                        subtitle = videoQualityLabel(videoQuality),
                        onClick = {
                            activeModal = SettingsModal.SingleChoice(
                                title = "Streaming video quality (Online)",
                                options = VideoQuality.entries.map { RadioOption(it, videoQualityLabel(it)) },
                                selectedValue = videoQuality,
                                onConfirm = { viewModel.setVideoQuality(it as VideoQuality) }
                            )
                        }
                    )
                    SettingItem(
                        title = "Offline mode",
                        subtitle = "Play downloaded songs only without network streaming",
                        switch = (offlineMode to { viewModel.setOfflineMode(it) })
                    )
                    SettingItem(
                        title = "Apple AutoMix",
                        subtitle = "When a song ends, automatically finds a similar tune matching its ending beat and transitions cleanly into it (audio only, off for music videos).",
                        smallSubtitle = true,
                        switch = (appleAutoMixEnabled to { viewModel.setAppleAutoMixEnabled(it) })
                    )
                    SettingItem(
                        title = "Crossfade",
                        subtitle = "Smoothly transition between songs by fading out the current track while fading in the next one.",
                        smallSubtitle = true,
                        switch = (crossfadeEnabled to { viewModel.setCrossfadeEnabled(it) })
                    )
                    AnimatedVisibility(visible = crossfadeEnabled) {
                        Column {
                            SettingItem(
                                title = "Crossfade duration",
                                subtitle = if (crossfadeDuration == 0) "Auto (AutoMix)" else "${crossfadeDuration}s",
                                onClick = {
                                    val durations = listOf(0, 1, 2, 3, 5, 8, 10, 12, 15, 20, 30)
                                    activeModal = SettingsModal.SingleChoice(
                                        title = "Crossfade duration",
                                        options = durations.map { sec ->
                                            val label = if (sec == 0) "Auto (AutoMix)" else "${sec}s"
                                            RadioOption(sec, label)
                                        },
                                        selectedValue = crossfadeDuration,
                                        onConfirm = { viewModel.setCrossfadeDuration(it as Int) }
                                    )
                                }
                            )
                            SettingItem(
                                title = "DJ-Style Transition",
                                subtitle = "Apply low-pass and high-pass filter sweeps during crossfade for a smoother, DJ-like transition (similar to Apple Music Automix).",
                                smallSubtitle = true,
                                switch = (crossfadeDjMode to { viewModel.setCrossfadeDjMode(it) })
                            )
                            SettingItem(
                                title = "Keep albums continuous",
                                subtitle = "Skip the crossfade between tracks of the same album, so albums meant to run without gaps still do.",
                                smallSubtitle = true,
                                switch = (crossfadeSkipAlbum to { viewModel.setCrossfadeSkipAlbum(it) })
                            )
                        }
                    }
                    SettingItem(
                        title = "Playback speed & pitch",
                        subtitle = String.format(
                            Locale.US,
                            "%.2f× speed · %.2f× pitch · Slowed/Nightcore presets",
                            playbackSpeed,
                            playbackPitch
                        ),
                        onClick = { showSpeedPitchSheet = true }
                    )
                    SettingItem(
                        title = "Stop playback on exit",
                        subtitle = "Stop background service when EcoDot is swiped from recents",
                        switch = (killServiceOnExit to { viewModel.setKillServiceOnExit(it) })
                    )
                }
            }

            // ── Offline Downloads ─────────────────────────────────────────────────
            item(key = "downloads_quality") {
                SettingGroup(title = "Downloads · Offline Quality") {
                    SettingItem(
                        title = "Audio download quality",
                        subtitle = audioDownloadQualityLabel(audioDownloadQuality),
                        smallSubtitle = true,
                        onClick = {
                            activeModal = SettingsModal.SingleChoice(
                                title = "Audio download quality (Offline)",
                                options = AudioQuality.entries.map { RadioOption(it, audioDownloadQualityLabel(it)) },
                                selectedValue = audioDownloadQuality,
                                onConfirm = { viewModel.setAudioDownloadQuality(it as AudioQuality) }
                            )
                        }
                    )
                    SettingItem(
                        title = "Video download quality",
                        subtitle = videoDownloadQualityLabel(videoDownloadQuality),
                        smallSubtitle = true,
                        onClick = {
                            activeModal = SettingsModal.SingleChoice(
                                title = "Video download quality (Offline)",
                                options = VideoQuality.entries.map { RadioOption(it, videoDownloadQualityLabel(it)) },
                                selectedValue = videoDownloadQuality,
                                onConfirm = { viewModel.setVideoDownloadQuality(it as VideoQuality) }
                            )
                        }
                    )
                    SettingItem(
                        title = "Save music videos with video",
                        subtitle = "When downloading a music video, save offline video using Video download quality above. Turn off to save audio only.",
                        smallSubtitle = true,
                        switch = (downloadMusicVideos to { viewModel.setDownloadMusicVideos(it) })
                    )
                }
            }

            // ── SponsorBlock ──────────────────────────────────────────────────────
            item(key = "sponsor_block") {
                SettingGroup(
                    title = "SponsorBlock",
                    footer = {
                        val footerText = buildAnnotatedString {
                            append("Skip sponsors, intros, and non-music parts powered by ")
                            withStyle(
                                SpanStyle(
                                    color = MaterialTheme.colorScheme.primary,
                                    textDecoration = TextDecoration.Underline
                                )
                            ) {
                                append("https://sponsor.ajay.app/")
                            }
                        }
                        Text(
                            text = footerText,
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 12.sp
                            ),
                            modifier = Modifier.clickable {
                                runCatching { uriHandler.openUri("https://sponsor.ajay.app/") }
                            }
                        )
                    }
                ) {
                    SettingItem(
                        title = "Enable SponsorBlock",
                        subtitle = "Automatically skip sponsored or non-music segments",
                        switch = (sponsorBlockEnabled to { viewModel.setSponsorBlockEnabled(it) })
                    )
                    val selectedSummary = if (sponsorBlockCategories.isEmpty()) {
                        "No categories selected"
                    } else {
                        SponsorBlockCategory.entries
                            .filter { it.key in sponsorBlockCategories }
                            .joinToString(", ") { it.displayName }
                    }
                    SettingItem(
                        title = "Categories to skip",
                        subtitle = selectedSummary,
                        isEnable = sponsorBlockEnabled,
                        onClick = {
                            activeModal = SettingsModal.MultiChoice(
                                title = "Categories to skip",
                                options = SponsorBlockCategory.entries.map { RadioOption(it.key, it.displayName) },
                                selectedValues = sponsorBlockCategories,
                                onConfirm = { chosen ->
                                    viewModel.setSponsorBlockCategories(chosen)
                                }
                            )
                        }
                    )
                }
            }

            // ── Backup & Restore (SimpMusic-style cross-reinstall persistence) ────
            item(key = "backup_restore") {
                SettingGroup(title = "Backup & Restore") {
                    SettingItem(
                        title = "Auto-backup timing",
                        subtitle = autoBackupSchedule.label,
                        onClick = {
                            activeModal = SettingsModal.SingleChoice(
                                title = "Auto-backup frequency",
                                options = BackupSchedule.entries.map { RadioOption(it, it.label) },
                                selectedValue = autoBackupSchedule,
                                onConfirm = { chosen ->
                                    viewModel.setAutoBackupSchedule(chosen as BackupSchedule)
                                }
                            )
                        }
                    )
                    SettingItem(
                        title = "Backup folder",
                        subtitle = autoBackupFolderLabel
                            ?: "Downloads/EcoDot (default, survives uninstall)",
                        smallSubtitle = true,
                        onClick = {
                            selectBackupFolderLauncher.launch(null)
                        }
                    )
                    SettingItem(
                        title = if (isBackupInProgress) "Backing up library..." else "Back up now",
                        subtitle = lastBackupSummary.ifBlank {
                            "Save playlists, Liked Songs, artists, history, EQ & preferences"
                        },
                        smallSubtitle = true,
                        isEnable = !isBackupInProgress,
                        onClick = {
                            viewModel.backupNow()
                        }
                    )
                    SettingItem(
                        title = "Export backup file (.ecodot)",
                        subtitle = "Save a portable copy to Downloads or cloud storage",
                        isEnable = !isBackupInProgress,
                        onClick = {
                            val dateTag = SimpleDateFormat("yyyyMMdd_HHmm", Locale.getDefault())
                                .format(Date())
                            exportBackupLauncher.launch("EcoDot_Backup_$dateTag.ecodot")
                        }
                    )
                    SettingItem(
                        title = "Restore from backup",
                        subtitle = "Import .ecodot archive after reinstall or on a new phone",
                        isEnable = !isBackupInProgress,
                        onClick = {
                            importBackupLauncher.launch(arrayOf("*/*"))
                        }
                    )
                    SettingItem(
                        title = "Import from Spotify",
                        subtitle = "Paste public Spotify link or import Exportify / YourLibrary files",
                        onClick = onImportSpotifyClick
                    )
                }
            }

            // ── Storage ───────────────────────────────────────────────────────────
            item(key = "storage") {
                val limitOptions = listOf(
                    0L to "Unlimited",
                    100L to "100 MB",
                    250L to "250 MB",
                    500L to "500 MB",
                    1024L to "1 GB",
                    2048L to "2 GB",
                    5120L to "5 GB"
                )
                val currentLimitLabel = limitOptions.firstOrNull { it.first == cacheLimitMb }?.second
                    ?: "$cacheLimitMb MB"

                SettingGroup(title = "Storage") {
                    SettingItem(
                        title = "Data saver",
                        subtitle = "Prefer lower bitrates when streaming on cellular connections",
                        switch = (dataSaver to { viewModel.setDataSaver(it) })
                    )
                    SettingItem(
                        title = "Player cache",
                        subtitle = formatBytesMb(storageStats.playerCacheBytes),
                        onClick = {
                            activeModal = SettingsModal.Confirm(
                                title = "Clear player cache?",
                                message = "Remove ${formatBytesMb(storageStats.playerCacheBytes)} of cached audio & video streams?",
                                confirmLabel = "Clear",
                                onConfirm = {
                                    viewModel.clearCache()
                                    Toast.makeText(context, "Player cache cleared", Toast.LENGTH_SHORT).show()
                                }
                            )
                        }
                    )
                    SettingItem(
                        title = "Downloaded cache",
                        subtitle = formatBytesMb(storageStats.downloadedBytes),
                        onClick = {
                            activeModal = SettingsModal.Confirm(
                                title = "Clear downloaded songs?",
                                message = "Delete ${formatBytesMb(storageStats.downloadedBytes)} of offline downloaded tracks?",
                                confirmLabel = "Clear",
                                onConfirm = {
                                    viewModel.clearDownloadsCache()
                                    Toast.makeText(context, "Downloads cleared", Toast.LENGTH_SHORT).show()
                                }
                            )
                        }
                    )
                    SettingItem(
                        title = "Thumbnail cache",
                        subtitle = formatBytesMb(storageStats.thumbnailCacheBytes),
                        onClick = {
                            activeModal = SettingsModal.Confirm(
                                title = "Clear thumbnail cache?",
                                message = "Remove ${formatBytesMb(storageStats.thumbnailCacheBytes)} of cached album artwork?",
                                confirmLabel = "Clear",
                                onConfirm = {
                                    viewModel.clearThumbnailCache()
                                    Toast.makeText(context, "Thumbnail cache cleared", Toast.LENGTH_SHORT).show()
                                }
                            )
                        }
                    )
                    SettingItem(
                        title = "Limit player cache",
                        subtitle = "$currentLimitLabel (takes effect on next cache initialization)",
                        onClick = {
                            activeModal = SettingsModal.SingleChoice(
                                title = "Limit player cache",
                                options = limitOptions.map { RadioOption(it.first, it.second) },
                                selectedValue = cacheLimitMb,
                                onConfirm = { chosen ->
                                    viewModel.setCacheLimitMb(chosen as Long)
                                }
                            )
                        }
                    )

                    StorageBreakdownView(stats = storageStats)
                }
            }

            // ── Lyrics & Romanization ─────────────────────────────────────────────
            item(key = "lyrics_settings") {
                SettingGroup(title = "Lyrics & Romanization") {
                    SettingItem(
                        title = "Lyrics style",
                        subtitle = "${lyricsStyle.label} · ${lyricsStyle.subtitle}",
                        smallSubtitle = true,
                        onClick = {
                            activeModal = SettingsModal.SingleChoice(
                                title = "Lyrics style",
                                options = com.example.ecodot.data.local.prefs.LyricsStyle.entries.map { style ->
                                    RadioOption(style, "${style.label} — ${style.subtitle}")
                                },
                                selectedValue = lyricsStyle,
                                onConfirm = { chosen ->
                                    viewModel.setLyricsStyle(chosen as com.example.ecodot.data.local.prefs.LyricsStyle)
                                }
                            )
                        }
                    )
                    SettingItem(
                        title = "Lyrics provider",
                        subtitle = "${lyricsProvider.label} · ${lyricsProvider.subtitle}",
                        smallSubtitle = true,
                        onClick = {
                            activeModal = SettingsModal.SingleChoice(
                                title = "Lyrics provider",
                                options = com.example.ecodot.data.remote.LyricsProvider.entries.map { provider ->
                                    RadioOption(provider, "${provider.label} — ${provider.subtitle}")
                                },
                                selectedValue = lyricsProvider,
                                onConfirm = { chosen ->
                                    viewModel.setLyricsProvider(chosen as com.example.ecodot.data.remote.LyricsProvider)
                                }
                            )
                        }
                    )
                    SettingItem(
                        title = "Romanize non-Latin lyrics",
                        subtitle = "Show readable phonetics under Hindi, Punjabi, Japanese, Korean, Arabic, Russian, and more",
                        smallSubtitle = true,
                        switch = (lyricsRomanizationEnabled to { viewModel.setLyricsRomanizationEnabled(it) })
                    )
                    val romSummary = if (lyricsRomanizationLanguages.isEmpty()) {
                        "All supported scripts (Auto · ${RomanizationLanguage.entries.size} languages)"
                    } else {
                        RomanizationLanguage.entries
                            .filter { it.name in lyricsRomanizationLanguages }
                            .joinToString(", ") { it.label }
                            .ifBlank { "All supported scripts" }
                    }
                    SettingItem(
                        title = "Romanization languages",
                        subtitle = romSummary,
                        isEnable = lyricsRomanizationEnabled,
                        onClick = {
                            val currentSelection = lyricsRomanizationLanguages.ifEmpty {
                                RomanizationLanguage.entries.map { it.name }.toSet()
                            }
                            activeModal = SettingsModal.MultiChoice(
                                title = "Romanization languages",
                                options = RomanizationLanguage.entries.map { RadioOption(it.name, "${it.label} (${it.subtitle})") },
                                selectedValues = currentSelection,
                                onConfirm = { chosen ->
                                    val normalized = if (chosen.isEmpty() || chosen.size == RomanizationLanguage.entries.size) {
                                        emptySet()
                                    } else {
                                        chosen
                                    }
                                    viewModel.setLyricsRomanizationLanguages(normalized)
                                }
                            )
                        }
                    )
                    SettingItem(
                        title = "Lyrics sync offset",
                        subtitle = "${LyricsTimingMath.formatSignedOffsetMs(lyricsOffsetMs)} · Adjust in ±100 ms steps if lyrics drift",
                        onClick = { showLyricsOffsetDialog = true }
                    )
                }
            }

            // ── Diagnostics & Logs ────────────────────────────────────────────────
            item(key = "diagnostics") {
                SettingGroup(title = "Diagnostics & Logs") {
                    SettingItem(
                        title = "Playback & crash logs",
                        subtitle = if (lastCrashSummary != null) {
                            "Crash report recorded · ${appLogEntries.size} log events"
                        } else {
                            "${appLogEntries.size} live playback, stream & download events"
                        },
                        onClick = { showLogsSheet = true }
                    )
                }
            }

            // ── About & Updates ───────────────────────────────────────────────────
            item(key = "about_us") {
                val isChecking = updateStatus is UpdateStatus.Checking
                val formattedLastCheck = remember(lastCheckTime) {
                    if (lastCheckTime <= 0L) {
                        "Tap to check latest release (GitHub & JSON)"
                    } else {
                        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
                        "Last checked at ${fmt.format(Date(lastCheckTime))}"
                    }
                }

                SettingGroup(title = "About & Updates") {
                    val aboutTokens = com.example.ecodot.ui.theme.LocalEcoDotThemeTokens.current
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        com.example.ecodot.ui.components.EcoDotBrandMark(
                            style = appLogoStyle,
                            size = 44.dp,
                            showBadge = true
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "EcoDot",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = aboutTokens.textPrimary
                            )
                            Text(
                                text = "$displayVersion · ${appLogoStyle.label}",
                                style = MaterialTheme.typography.bodySmall,
                                color = aboutTokens.textSecondary
                            )
                        }
                    }
                    HorizontalDivider(
                        color = aboutTokens.borderSubtle,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                    SettingItem(
                        title = "Version",
                        subtitle = "EcoDot $displayVersion · ${com.example.ecodot.data.local.prefs.UserPreferencesManager.APP_DESCRIPTION}",
                        smallSubtitle = true
                    )
                    SettingItem(
                        title = "Auto check for updates",
                        subtitle = "Check for a new release automatically when the app starts",
                        switch = (autoCheckUpdates to { viewModel.setAutoCheckUpdates(it) })
                    )
                    SettingItem(
                        title = "Check for updates",
                        subtitle = if (isChecking) "Checking..." else formattedLastCheck,
                        isEnable = !isChecking,
                        onClick = {
                            lastManualCheckTime = System.currentTimeMillis()
                            viewModel.checkForUpdates(force = true)
                        }
                    )
                    SettingItem(
                        title = "GitHub repository",
                        subtitle = "Debug01-dEoW/EcoDot-MusicApp · Source code & documentation",
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(
                                        Intent.ACTION_VIEW,
                                        Uri.parse(com.example.ecodot.data.local.prefs.UserPreferencesManager.DEFAULT_GITHUB_REPO_URL)
                                    )
                                )
                            }
                        }
                    )
                    SettingItem(
                        title = "Releases & changelogs",
                        subtitle = "View published APKs & release notes on GitHub",
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(
                                        Intent.ACTION_VIEW,
                                        Uri.parse(com.example.ecodot.data.local.prefs.UserPreferencesManager.DEFAULT_GITHUB_RELEASES_URL)
                                    )
                                )
                            }
                        }
                    )
                    SettingItem(
                        title = "Developer GitHub",
                        subtitle = "Made by Debug01-dEoW aka Deep · github.com/Debug01-dEoW",
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(
                                        Intent.ACTION_VIEW,
                                        Uri.parse(com.example.ecodot.data.local.prefs.UserPreferencesManager.DEFAULT_GITHUB_PROFILE_URL)
                                    )
                                )
                            }
                        }
                    )
                    SettingItem(
                        title = "Rate & star EcoDot",
                        subtitle = if (hasCompletedAppReview && appReviewRating > 0) {
                            "Rated $appReviewRating/5 ★ · Open GitHub repo"
                        } else {
                            "Rate EcoDot out of 5 stars & star on GitHub"
                        },
                        onClick = { viewModel.openReviewPromptManually() }
                    )
                    SettingItem(
                        title = "Privacy policy",
                        subtitle = "View source & privacy information on GitHub",
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(
                                        Intent.ACTION_VIEW,
                                        Uri.parse("${com.example.ecodot.data.local.prefs.UserPreferencesManager.DEFAULT_GITHUB_REPO_URL}#readme")
                                    )
                                )
                            }
                        }
                    )
                    SettingItem(
                        title = "Email feedback",
                        subtitle = "deep082008.patel@gmail.com",
                        onClick = {
                            runCatching {
                                val intent = Intent(Intent.ACTION_SENDTO).apply {
                                    data = Uri.parse("mailto:deep082008.patel@gmail.com")
                                    putExtra(Intent.EXTRA_SUBJECT, "EcoDot $displayVersion Feedback")
                                }
                                context.startActivity(intent)
                            }
                        }
                    )
                }
            }
        }
        }

        // Clean pinned top bar matching SimpMusic Settings (zero glass blur)
        val settingBarTint = MaterialTheme.colorScheme.background
        AnimatedVisibility(
            visible = showPinnedBar,
            enter = fadeIn(animationSpec = tween(120)),
            exit = fadeOut(animationSpec = tween(120)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .widthIn(max = 820.dp)
                .displayCutoutPadding()
        ) {
            SettingTopBar(
                onBack = onBack,
                modifier = Modifier.background(settingBarTint.copy(alpha = 0.96f))
            )
        }

        // Render modal pickers & confirmation dialogs
        RenderSettingsModal(
            modal = activeModal,
            onDismiss = { activeModal = null }
        )

        pendingRestoreUri?.let { uriToRestore ->
            AlertDialog(
                onDismissRequest = { pendingRestoreUri = null },
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                title = {
                    Text(
                        text = "Restore EcoDot Backup",
                        fontWeight = FontWeight.SemiBold
                    )
                },
                text = {
                    Text(
                        text = "Choose how to restore your playlists, Liked Songs, followed artists, history, EQ presets, and settings:\n\n" +
                            "• Merge adds missing playlists, artists, and tracks without deleting current items.\n" +
                            "• Replace overwrites current library data with the backup.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                },
                confirmButton = {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(
                            onClick = {
                                pendingRestoreUri = null
                                viewModel.restoreFromUri(uriToRestore, RestoreMode.REPLACE)
                            }
                        ) {
                            Text("Replace", color = MaterialTheme.colorScheme.error)
                        }
                        Button(
                            onClick = {
                                pendingRestoreUri = null
                                viewModel.restoreFromUri(uriToRestore, RestoreMode.MERGE)
                            }
                        ) {
                            Text("Merge")
                        }
                    }
                },
                dismissButton = {
                    TextButton(onClick = { pendingRestoreUri = null }) {
                        Text("Cancel")
                    }
                }
            )
        }

        if (showThemeMenuDialog) {
            ThemeColorMenuDialog(
                sources = availableThemes,
                selectedSource = themeColorSource,
                albumDominant = dominantColor,
                albumAccent = albumAccentColor,
                onDismiss = { showThemeMenuDialog = false },
                onConfirm = { chosen ->
                    viewModel.setThemeColorSource(chosen)
                    showThemeMenuDialog = false
                }
            )
        }

        if (showDeveloperSupportDialog) {
            com.example.ecodot.ui.components.DeveloperSupportDialog(
                onDismiss = { showDeveloperSupportDialog = false }
            )
        }

        if (showLyricsOffsetDialog) {
            AlertDialog(
                onDismissRequest = { showLyricsOffsetDialog = false },
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                title = {
                    Text(
                        text = "Lyrics Sync Offset",
                        fontWeight = FontWeight.SemiBold
                    )
                },
                text = {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = LyricsTimingMath.formatSignedOffsetMs(lyricsOffsetMs),
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Positive values delay lyrics (+100 ms). Negative values show lyrics earlier (-100 ms).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { viewModel.adjustLyricsOffsetMs(-500) },
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)
                            ) {
                                Text("-500", fontSize = 12.sp)
                            }
                            OutlinedButton(
                                onClick = { viewModel.adjustLyricsOffsetMs(-LyricsTimingMath.STEP_MS) },
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)
                            ) {
                                Text("-100 ms", fontSize = 12.sp)
                            }
                            OutlinedButton(
                                onClick = { viewModel.adjustLyricsOffsetMs(LyricsTimingMath.STEP_MS) },
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)
                            ) {
                                Text("+100 ms", fontSize = 12.sp)
                            }
                            OutlinedButton(
                                onClick = { viewModel.adjustLyricsOffsetMs(500) },
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)
                            ) {
                                Text("+500", fontSize = 12.sp)
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showLyricsOffsetDialog = false }) {
                        Text("Done", fontWeight = FontWeight.SemiBold)
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { viewModel.resetLyricsOffsetMs() },
                        enabled = lyricsOffsetMs != 0
                    ) {
                        Text("Reset (0 ms)")
                    }
                }
            )
        }

        if (showSpeedPitchSheet) {
            SpeedPitchBottomSheet(
                speed = playbackSpeed,
                pitch = playbackPitch,
                onUpdateParameters = { s, p -> viewModel.setPlaybackSpeedAndPitch(s, p) },
                onReset = { viewModel.resetPlaybackSpeedAndPitch() },
                onDismiss = { showSpeedPitchSheet = false }
            )
        }

        if (showLogsSheet) {
            AppLogsBottomSheet(onDismiss = { showLogsSheet = false })
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingTopBar(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    windowInsets: WindowInsets = TopAppBarDefaults.windowInsets
) {
    TopAppBar(
        title = {
            Text(
                text = "Settings",
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 22.sp,
                    letterSpacing = (-0.35).sp
                ),
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        navigationIcon = {
            IconButton(
                onClick = onBack,
                modifier = Modifier.padding(horizontal = 4.dp)
            ) {
                Icon(
                    imageVector = SimpIcons.ArrowBackIos,
                    contentDescription = "Back",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(20.dp)
                )
            }
        },
        windowInsets = windowInsets,
        modifier = modifier,
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = Color.Transparent
        )
    )
}

@Composable
private fun StorageBreakdownView(stats: com.example.ecodot.playback.StorageStats) {
    val total = stats.totalBytes.coerceAtLeast(1L).toFloat()
    val otherFraction = (stats.otherAppBytes / total).coerceIn(0f, 1f)
    val downloadsFraction = (stats.downloadedBytes / total).coerceIn(0f, 1f)
    val playerCacheFraction = (stats.playerCacheBytes / total).coerceIn(0f, 1f)
    val thumbFraction = (stats.thumbnailCacheBytes / total).coerceIn(0f, 1f)
    val dbFraction = (stats.databaseBytes / total).coerceIn(0f, 1f)
    val freeFraction = (stats.freeBytes / total).coerceIn(0f, 1f)

    val otherColor = MaterialTheme.colorScheme.primary
    val downloadsColor = Color(0xFF34D399)
    val playerCacheColor = Color(0xFFFBBF24)
    val thumbColor = Color(0xFFF472B6)
    val dbColor = Color.White
    val freeColor = MaterialTheme.colorScheme.surfaceContainerHighest

    val dividerColor = MaterialTheme.colorScheme.outlineVariant
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        HorizontalDivider(color = dividerColor, thickness = 0.5.dp)
        Spacer(Modifier.height(14.dp))

        var barWidthPx by remember { mutableIntStateOf(0) }
        val localDensity = LocalDensity.current
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(freeColor)
                .onGloballyPositioned { coords ->
                    barWidthPx = coords.size.width
                }
        ) {
            if (barWidthPx > 0) {
                val totalDp = with(localDensity) { barWidthPx.toDp() }
                val segments = listOf(
                    otherFraction to otherColor,
                    downloadsFraction to downloadsColor,
                    playerCacheFraction to playerCacheColor,
                    thumbFraction to thumbColor,
                    dbFraction to dbColor,
                    freeFraction to freeColor
                )
                segments.forEach { (fraction, color) ->
                    val minVisible = if (fraction > 0f && totalDp * fraction < 2.dp) 2.dp else totalDp * fraction
                    if (fraction > 0f) {
                        Box(
                            modifier = Modifier
                                .width(minVisible)
                                .fillMaxHeight()
                                .background(color)
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        StorageLegendRow(otherColor, "Other apps", formatBytesGbOrMb(stats.otherAppBytes))
        StorageLegendRow(downloadsColor, "Downloaded cache", formatBytesMb(stats.downloadedBytes))
        StorageLegendRow(playerCacheColor, "Player cache", formatBytesMb(stats.playerCacheBytes))
        StorageLegendRow(thumbColor, "Thumbnail cache", formatBytesMb(stats.thumbnailCacheBytes))
        StorageLegendRow(dbColor, "Database", formatBytesMb(stats.databaseBytes))
        StorageLegendRow(Color.LightGray, "Free space", formatBytesGbOrMb(stats.freeBytes))
    }
}

@Composable
private fun StorageLegendRow(dotColor: Color, label: String, sizeLabel: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
    ) {
        Box(
            modifier = Modifier
                .size(11.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = sizeLabel,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun RenderSettingsModal(
    modal: SettingsModal?,
    onDismiss: () -> Unit
) {
    if (modal == null) return

    when (modal) {
        is SettingsModal.SingleChoice -> {
            var selected by remember(modal) { mutableStateOf(modal.selectedValue) }
            AlertDialog(
                onDismissRequest = onDismiss,
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                title = {
                    Text(
                        text = modal.title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                },
                text = {
                    LazyColumn(modifier = Modifier.heightIn(max = 420.dp)) {
                        items(modal.options) { opt ->
                            val isSelected = selected == opt.value
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { selected = opt.value }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = isSelected,
                                    onClick = { selected = opt.value }
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = opt.label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    modifier = Modifier
                                        .weight(1f)
                                        .basicMarquee(
                                            iterations = Int.MAX_VALUE,
                                            animationMode = MarqueeAnimationMode.Immediately
                                        )
                                        .focusable()
                                )
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        modal.onConfirm(selected)
                        onDismiss()
                    }) {
                        Text("Change", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            )
        }

        is SettingsModal.MultiChoice -> {
            var checkedSet by remember(modal) { mutableStateOf(modal.selectedValues) }
            AlertDialog(
                onDismissRequest = onDismiss,
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                title = {
                    Text(
                        text = modal.title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                },
                text = {
                    LazyColumn(modifier = Modifier.heightIn(max = 420.dp)) {
                        items(modal.options) { opt ->
                            val isChecked = opt.value in checkedSet
                            val toggle = {
                                checkedSet = if (isChecked) {
                                    checkedSet - opt.value
                                } else {
                                    checkedSet + opt.value
                                }
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { toggle() }
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = isChecked,
                                    onCheckedChange = { toggle() }
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = opt.label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        modal.onConfirm(checkedSet)
                        onDismiss()
                    }) {
                        Text("Save", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            )
        }

        is SettingsModal.Confirm -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                title = {
                    Text(
                        text = modal.title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                },
                text = {
                    Text(
                        text = modal.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        modal.onConfirm()
                        onDismiss()
                    }) {
                        Text(modal.confirmLabel, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            )
        }
    }
}

@Composable
private fun ThemeColorMenuDialog(
    sources: List<ThemeColorSource>,
    selectedSource: ThemeColorSource,
    albumDominant: Color,
    albumAccent: Color,
    onDismiss: () -> Unit,
    onConfirm: (ThemeColorSource) -> Unit
) {
    var pendingChoice by remember(selectedSource) { mutableStateOf(selectedSource) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = {
            Column {
                Text(
                    text = "Theme color",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = "Cool + warm gradients · includes Christmas & Winter",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                sources.forEach { source ->
                    val spec = remember(source, albumDominant, albumAccent) {
                        AestheticThemeCatalog.resolve(
                            source = source,
                            albumDominant = albumDominant,
                            albumAccent = albumAccent
                        )
                    }
                    val isSelected = pendingChoice == source
                    val rowShape = RoundedCornerShape(14.dp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(rowShape)
                            .background(
                                if (isSelected) spec.accentColor.copy(alpha = 0.14f)
                                else MaterialTheme.colorScheme.surfaceContainer
                            )
                            .border(
                                width = if (isSelected) 1.25.dp else 0.75.dp,
                                color = if (isSelected) spec.accentColor.copy(alpha = 0.85f) else MaterialTheme.colorScheme.outlineVariant,
                                shape = rowShape
                            )
                            .clickable { pendingChoice = source }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(androidx.compose.ui.graphics.Brush.linearGradient(spec.previewStops))
                                .border(0.75.dp, Color.White.copy(alpha = 0.25f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isSelected) {
                                Icon(
                                    imageVector = SimpIcons.Check,
                                    contentDescription = "Selected",
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = spec.title,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1
                            )
                            Text(
                                text = spec.tagline,
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                        RadioButton(
                            selected = isSelected,
                            onClick = { pendingChoice = source },
                            colors = RadioButtonDefaults.colors(
                                selectedColor = spec.accentColor,
                                unselectedColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(pendingChoice) }) {
                Text("Apply", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    )
}

fun parseHexColor(hex: String): Color? {
    val clean = hex.removePrefix("#").trim()
    val full = when (clean.length) {
        6 -> "FF$clean"
        8 -> clean
        else -> return null
    }
    return try {
        Color(full.toLong(16))
    } catch (e: Exception) {
        null
    }
}

private fun playerStyleLabel(style: PlayerStyle): String = when (style) {
    PlayerStyle.MATERIAL_CUBE -> "Material Cube · Default · Morphing M3 Ring, Blur Canvas & Expressive Lyrics"
    PlayerStyle.APPLE_MUSIC -> "Apple Music · Mesh Backdrop, Lyric Strip & Dock"
}

private fun audioQualityLabel(q: AudioQuality): String = when (q) {
    AudioQuality.LOW -> "Online · Low (~48 kbps · saves mobile data)"
    AudioQuality.NORMAL -> "Online · Normal (~128 kbps · balanced)"
    AudioQuality.HIGH -> "Online · High (up to 256 kbps Opus)"
    AudioQuality.HIGH_AAC -> "Online · High AAC (up to 256 kbps M4A)"
}

private fun videoQualityLabel(q: VideoQuality): String = when (q) {
    VideoQuality.LOW -> "Online · Low (360p · saves mobile data)"
    VideoQuality.NORMAL -> "Online · Normal (720p HD · balanced)"
    VideoQuality.HIGH -> "Online · High (1080p Full HD · sharpest)"
}

private fun audioDownloadQualityLabel(q: AudioQuality): String = when (q) {
    AudioQuality.LOW -> "Low · ~48–64 kbps (~1.5 MB/song · smallest)"
    AudioQuality.NORMAL -> "Normal · ~128 kbps (~3.5 MB/song · balanced)"
    AudioQuality.HIGH -> "High · 160–256 kbps Opus (~5–7 MB/song · best clarity)"
    AudioQuality.HIGH_AAC -> "High AAC · 128–256 kbps M4A (~4–7 MB/song · max compatibility)"
}

private fun videoDownloadQualityLabel(q: VideoQuality): String = when (q) {
    VideoQuality.LOW -> "Low · 360p–480p (~10–20 MB/video · fast & compact)"
    VideoQuality.NORMAL -> "Normal · 720p HD (~25–45 MB/video · sharp & balanced)"
    VideoQuality.HIGH -> "High · 1080p Full HD (~55–100 MB/video · crispest)"
}

private fun formatBytesMb(bytes: Long): String {
    if (bytes <= 0L) return "0 MB"
    val mb = bytes / (1024f * 1024f)
    return if (mb < 1f) String.format(Locale.US, "%.2f MB", mb) else String.format(Locale.US, "%.1f MB", mb)
}

private fun formatBytesGbOrMb(bytes: Long): String {
    if (bytes <= 0L) return "0 MB"
    val gb = bytes / (1024f * 1024f * 1024f)
    return if (gb >= 1f) String.format(Locale.US, "%.2f GB", gb) else formatBytesMb(bytes)
}

@Composable
private fun AppIconPickerRow(
    selectedStyle: AppLogoStyle,
    accentColor: Color,
    tokens: com.example.ecodot.ui.theme.EcoDotThemeTokens,
    onSelectStyle: (AppLogoStyle) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "App icon",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = tokens.textPrimary
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${selectedStyle.label} · ${selectedStyle.subtitle}",
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.textSecondary
                )
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            AppLogoStyle.entries.forEach { style ->
                val isSelected = style == selectedStyle
                val shortChipLabel = when (style) {
                    AppLogoStyle.AURA_GRADIENT -> "Aura"
                    AppLogoStyle.LIQUID_CRYSTAL -> "Crystal"
                    AppLogoStyle.MONOCHROME_SATIN -> "Mono"
                    AppLogoStyle.CHROMATIC_GLASS -> "Prism"
                    AppLogoStyle.PRISM_GOLD -> "Gold"
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .width(74.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (isSelected) accentColor.copy(alpha = 0.14f) else tokens.surfaceElevated.copy(alpha = 0.55f)
                        )
                        .border(
                            width = if (isSelected) 1.5.dp else 0.75.dp,
                            color = if (isSelected) accentColor else tokens.borderSubtle,
                            shape = RoundedCornerShape(14.dp)
                        )
                        .clickable { onSelectStyle(style) }
                        .padding(vertical = 8.dp, horizontal = 6.dp)
                ) {
                    Box(contentAlignment = Alignment.TopEnd) {
                        Image(
                            painter = painterResource(id = AppIconManager.previewDrawableFor(style)),
                            contentDescription = style.label,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(50.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )
                        if (isSelected) {
                            Box(
                                modifier = Modifier
                                    .padding(2.dp)
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .background(accentColor),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = SimpIcons.Check,
                                    contentDescription = "Selected",
                                    tint = Color.Black,
                                    modifier = Modifier.size(11.dp)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = shortChipLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (isSelected) tokens.textPrimary else tokens.textSecondary,
                        maxLines = 1
                    )
                }
            }
        }
    }
    HorizontalDivider(
        color = tokens.borderSubtle,
        modifier = Modifier.padding(horizontal = 16.dp)
    )
}
