package com.example.ecodot
import com.example.ecodot.ui.theme.SimpIcons
import com.example.ecodot.ui.theme.Home
import com.example.ecodot.ui.theme.LibraryMusic
import com.example.ecodot.ui.theme.Search
import com.example.ecodot.ui.theme.Wifi
import com.example.ecodot.ui.theme.WifiOff

import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.drawable.Icon as AndroidIcon
import android.os.Build
import android.os.Bundle
import android.util.Rational
import androidx.core.content.ContextCompat
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.zIndex
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.*
import androidx.navigation.navArgument
import androidx.navigation.NavGraph.Companion.findStartDestination
import com.example.ecodot.ui.components.EcoDotSplashOverlay
import com.example.ecodot.ui.components.FloatingMiniVideoOverlay
import com.example.ecodot.ui.components.LocalBackdrop
import com.example.ecodot.ui.components.LocalLiquidGlassEnabled
import com.example.ecodot.ui.components.MiniPlayer
import com.example.ecodot.ui.components.ProfileNavigationDrawerOverlay
import com.example.ecodot.ui.components.SimpBottomNavigationBar
import com.example.ecodot.ui.components.SystemPipVideoSurface
import com.example.ecodot.ui.components.liquidGlass
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.colorControls
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.highlight.HighlightStyle
import com.example.ecodot.ui.screens.HomeScreen
import com.example.ecodot.ui.screens.LibraryScreen
import com.example.ecodot.ui.screens.NowPlayingScreen
import com.example.ecodot.ui.theme.EcoDotRed
import com.example.ecodot.ui.theme.EcoDotTheme
import com.example.ecodot.ui.theme.LocalEcoDotThemeTokens
import com.example.ecodot.ui.viewmodel.MusicViewModel
import com.example.ecodot.util.RequestNotificationPermission
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.HazeDefaults
import dev.chrisbanes.haze.HazeStyle
import kotlinx.coroutines.delay
import com.example.ecodot.ui.components.UpdateDialog
import com.example.ecodot.util.UpdateStatus
import com.example.ecodot.util.updateInfoOrNull

val LocalHazeState = compositionLocalOf { HazeState() }

class MainActivity : ComponentActivity() {
    companion object {
        // Ensures the branded launch splash plays cleanly once per cold start (never on rotation).
        private var hasShownColdSplash = false
        private const val ACTION_PIP_TOGGLE_PLAYBACK = "com.example.ecodot.ACTION_PIP_TOGGLE_PLAYBACK"
        private const val REQ_PIP_TOGGLE_PLAYBACK = 4102
    }

    private val isInPipModeState = mutableStateOf(false)
    private var activeViewModel: MusicViewModel? = null
    private var canAutoEnterPip: Boolean = false
    private var pipIsPlaying: Boolean = false

    private val pipActionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == ACTION_PIP_TOGGLE_PLAYBACK) {
                activeViewModel?.togglePlayback()
            }
        }
    }

    private fun buildPipParams(isPlaying: Boolean, autoEnter: Boolean): PictureInPictureParams? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return null
        val toggleIntent = Intent(ACTION_PIP_TOGGLE_PLAYBACK).setPackage(packageName)
        val pendingIntent = PendingIntent.getBroadcast(
            this,
            REQ_PIP_TOGGLE_PLAYBACK,
            toggleIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val actionIcon = AndroidIcon.createWithResource(
            this,
            if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
        )
        val actionTitle = if (isPlaying) "Pause" else "Play"
        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(Rational(16, 9))
            .setActions(listOf(RemoteAction(actionIcon, actionTitle, actionTitle, pendingIntent)))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(autoEnter)
            builder.setSeamlessResizeEnabled(true)
        }
        return builder.build()
    }

    private fun updateSystemPipParams(isPlaying: Boolean, autoEnter: Boolean) {
        canAutoEnterPip = autoEnter
        pipIsPlaying = isPlaying
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        if (!packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_PICTURE_IN_PICTURE)) return
        runCatching {
            buildPipParams(isPlaying, autoEnter)?.let { setPictureInPictureParams(it) }
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT in Build.VERSION_CODES.O until Build.VERSION_CODES.S &&
            canAutoEnterPip &&
            !isInPipModeState.value &&
            packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_PICTURE_IN_PICTURE)
        ) {
            runCatching {
                buildPipParams(pipIsPlaying, autoEnter = true)?.let { enterPictureInPictureMode(it) }
            }
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipModeState.value = isInPictureInPictureMode
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(pipActionReceiver) }
        activeViewModel = null
        super.onDestroy()
    }

    private data class PendingNotificationAction(
        val id: Long = System.nanoTime(),
        val openUpdate: Boolean = false,
        val startDownload: Boolean = false,
        val openSupport: Boolean = false,
        val openNowPlaying: Boolean = false,
        val navRoute: String? = null
    )

    private val pendingNotificationAction = mutableStateOf<PendingNotificationAction?>(null)

    private fun consumeNotificationIntent(intent: Intent?) {
        if (intent == null) return
        val openUpdate = intent.getBooleanExtra(
            com.example.ecodot.notifications.EcoDotNotificationManager.EXTRA_OPEN_UPDATE,
            false
        )
        val startDownload = intent.getBooleanExtra(
            com.example.ecodot.notifications.EcoDotNotificationManager.EXTRA_START_DOWNLOAD,
            false
        )
        val openSupport = intent.getBooleanExtra(
            com.example.ecodot.notifications.EcoDotNotificationManager.EXTRA_OPEN_SUPPORT,
            false
        )
        val openNowPlaying = intent.getBooleanExtra(
            com.example.ecodot.widget.EcoDotPlayerWidgetProvider.EXTRA_OPEN_NOW_PLAYING,
            false
        )
        val navRoute = intent.getStringExtra(
            com.example.ecodot.notifications.EcoDotNotificationManager.EXTRA_NAV_ROUTE
        )
        if (openUpdate || startDownload || openSupport || openNowPlaying || !navRoute.isNullOrBlank()) {
            pendingNotificationAction.value = PendingNotificationAction(
                openUpdate = openUpdate,
                startDownload = startDownload,
                openSupport = openSupport,
                openNowPlaying = openNowPlaying,
                navRoute = navRoute
            )
            intent.removeExtra(com.example.ecodot.notifications.EcoDotNotificationManager.EXTRA_OPEN_UPDATE)
            intent.removeExtra(com.example.ecodot.notifications.EcoDotNotificationManager.EXTRA_START_DOWNLOAD)
            intent.removeExtra(com.example.ecodot.notifications.EcoDotNotificationManager.EXTRA_OPEN_SUPPORT)
            intent.removeExtra(com.example.ecodot.widget.EcoDotPlayerWidgetProvider.EXTRA_OPEN_NOW_PLAYING)
            intent.removeExtra(com.example.ecodot.notifications.EcoDotNotificationManager.EXTRA_NAV_ROUTE)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeNotificationIntent(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        splashScreen.setOnExitAnimationListener { splashProvider ->
            splashProvider.view.animate()
                .alpha(0f)
                .setDuration(180L)
                .withEndAction { splashProvider.remove() }
                .start()
        }
        super.onCreate(savedInstanceState)
        consumeNotificationIntent(intent)
        ContextCompat.registerReceiver(
            this,
            pipActionReceiver,
            IntentFilter(ACTION_PIP_TOGGLE_PLAYBACK),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        enableEdgeToEdge()
        enableHighestRefreshRate()
        setContent {
            val viewModel: MusicViewModel = viewModel()
            SideEffect { activeViewModel = viewModel }
            
            // Sync progress updater with activity lifecycle (stops background polling to save CPU)
            val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
            DisposableEffect(lifecycleOwner) {
                val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
                    when (event) {
                        androidx.lifecycle.Lifecycle.Event.ON_START -> {
                            viewModel.startPositionUpdater()
                        }
                        androidx.lifecycle.Lifecycle.Event.ON_STOP -> {
                            viewModel.stopPositionUpdater()
                        }
                        else -> {}
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose {
                    lifecycleOwner.lifecycle.removeObserver(observer)
                }
            }

            val dominantColor by viewModel.dominantColor.collectAsState()
            val accentColor by viewModel.accentColor.collectAsState()
            val themeMode by viewModel.themeMode.collectAsState()
            val themeColorSource by viewModel.themeColorSource.collectAsState()
            val customThemeColorHex by viewModel.customThemeColorHex.collectAsState()
            val liquidGlassEnabled by viewModel.liquidGlassEnabled.collectAsState()
            val liquidGlassTint by viewModel.liquidGlassTint.collectAsState()
            val winterSnowEnabled by viewModel.winterSnowEnabled.collectAsState()
            val appLogoStyle by viewModel.appLogoStyle.collectAsState()
            val isPlaying by viewModel.isPlaying.collectAsState()
            val lyricsOffsetMs by viewModel.lyricsOffsetMs.collectAsState()
            val lyricsStyle by viewModel.lyricsStyle.collectAsState()
            val lyricsProvider by viewModel.lyricsProvider.collectAsState()
            val lyricsRomanizationEnabled by viewModel.lyricsRomanizationEnabled.collectAsState()
            val lyricsRomanizationLanguages by viewModel.lyricsRomanizationLanguages.collectAsState()
            val appContext = androidx.compose.ui.platform.LocalContext.current

            LaunchedEffect(Unit) {
                com.example.ecodot.util.AppIconManager.syncLauncherIconState(appContext, viewModel.userPrefs)
                // One-time upgrade reset: move existing users to Greyscale (Default) on Build 41 (1.32v)
                val currentBuild = viewModel.appUpdateManager.currentVersionCode
                if (viewModel.userPrefs.lastThemeResetVersionCode < 41L && currentBuild >= 41L) {
                    viewModel.setThemeColorSource(com.example.ecodot.data.local.prefs.ThemeColorSource.GREYSCALE)
                    viewModel.userPrefs.lastThemeResetVersionCode = 41L
                }
            }

            val activeThemeSpec = remember(themeColorSource, accentColor, dominantColor) {
                com.example.ecodot.ui.theme.AestheticThemeCatalog.resolve(
                    source = themeColorSource,
                    albumDominant = dominantColor,
                    albumAccent = accentColor
                )
            }

            EcoDotTheme(
                themeMode = themeMode,
                dominantColor = activeThemeSpec.dominantGlowColor,
                accentColor = activeThemeSpec.accentColor,
                themeSpec = activeThemeSpec,
                isPlaying = isPlaying
            ) {
                val navController = rememberNavController()
                val currentTrack by viewModel.currentTrack.collectAsState()
                val hasTrackLoaded by viewModel.hasTrackLoaded.collectAsState()
                val isCurrentTrackLiked by viewModel.isCurrentTrackLiked.collectAsState()
                val isVideoMode by viewModel.isVideoMode.collectAsState()
                val mediaController by viewModel.controller.collectAsState()
                val userProfile by viewModel.userProfile.collectAsState()
                val unreadNotificationsCount by viewModel.totalUnreadNotificationsCount.collectAsState()
                val updateStatus by viewModel.updateStatus.collectAsState()
                val authSession by viewModel.authSessionState.collectAsState()
                val showAuthGateModal by viewModel.showAuthGate.collectAsState()
                val pendingNewDeviceOtp by viewModel.pendingNewDeviceOtp.collectAsState()
                val pendingUsernameSetup by viewModel.pendingUsernameSetup.collectAsState()
                val isAuthGateVisible = authSession.mode == com.example.ecodot.domain.model.AuthMode.UNAUTHENTICATED || showAuthGateModal || pendingNewDeviceOtp || pendingUsernameSetup
                val isInPipMode by isInPipModeState

                val navBackStackEntry by navController.currentBackStackEntryAsState()
                val currentDestination = navBackStackEntry?.destination?.route

                var isNowPlayingVisible by remember { mutableStateOf(false) }
                var isEqualizerVisible by remember { mutableStateOf(false) }
                var isVideoPlayerVisible by remember { mutableStateOf(false) }
                var isProfileDrawerOpen by remember { mutableStateOf(false) }
                var isMiniVideoDismissed by remember { mutableStateOf(false) }
                var showDeveloperSupportDialog by remember { mutableStateOf(false) }
                var showLaunchSplash by remember { mutableStateOf(!hasShownColdSplash) }

                val isTrackVideoForUi = remember(currentTrack?.id, currentTrack?.path, currentTrack?.album, isVideoMode) {
                    currentTrack != null && (isVideoMode || viewModel.isTrackVideo(currentTrack))
                }
                LaunchedEffect(currentTrack?.id) {
                    isMiniVideoDismissed = false
                }
                LaunchedEffect(isNowPlayingVisible) {
                    if (isNowPlayingVisible) {
                        isMiniVideoDismissed = false
                        isProfileDrawerOpen = false
                    }
                }
                val allowVideoPip = !showLaunchSplash && !isAuthGateVisible && hasTrackLoaded && isTrackVideoForUi && isPlaying
                LaunchedEffect(allowVideoPip, isPlaying, isTrackVideoForUi, currentTrack?.id) {
                    updateSystemPipParams(isPlaying = isPlaying, autoEnter = allowVideoPip)
                }

                val activeNotifAction by pendingNotificationAction
                LaunchedEffect(activeNotifAction?.id) {
                    val action = activeNotifAction ?: return@LaunchedEffect
                    isProfileDrawerOpen = false
                    isNowPlayingVisible = false
                    isEqualizerVisible = false
                    isVideoPlayerVisible = false
                    val route = action.navRoute
                    if (!route.isNullOrBlank()) {
                        runCatching {
                            navController.navigate(route) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        }
                    }
                    if (action.openSupport) {
                        showDeveloperSupportDialog = true
                    }
                    if (action.openNowPlaying && currentTrack != null) {
                        isNowPlayingVisible = true
                    }
                    if (action.openUpdate || action.startDownload) {
                        viewModel.checkForUpdates(
                            force = true,
                            startDownloadImmediately = action.startDownload
                        )
                    }
                    pendingNotificationAction.value = null
                }
                val appHazeState = remember { HazeState() }
                val appBackdrop = rememberLayerBackdrop()

                val networkState by viewModel.networkState.collectAsState()
                var showOfflineBanner by remember { mutableStateOf(false) }
                var bannerMessage by remember { mutableStateOf("") }
                var isBannerSuccess by remember { mutableStateOf(false) }
                var wasOffline by remember { mutableStateOf(false) }

                LaunchedEffect(networkState.isConnected) {
                    if (!networkState.isConnected) {
                        wasOffline = true
                        bannerMessage = "No Internet Connection. Playing downloads only."
                        isBannerSuccess = false
                        showOfflineBanner = true
                        delay(4_000L)
                        showOfflineBanner = false
                    } else if (wasOffline) {
                        wasOffline = false
                        bannerMessage = "Back Online!"
                        isBannerSuccess = true
                        showOfflineBanner = true
                        delay(2_500L)
                        showOfflineBanner = false
                    }
                }

                RequestNotificationPermission()

                val deviceTilt by com.example.ecodot.ui.components.rememberDeviceTilt()
                val windowInfo = com.example.ecodot.ui.components.rememberEcoDotWindowInfo()
                val showInAppMiniVideo = !isInPipMode &&
                    !isNowPlayingVisible &&
                    !isEqualizerVisible &&
                    !isAuthGateVisible &&
                    !showLaunchSplash &&
                    hasTrackLoaded &&
                    currentTrack != null &&
                    isTrackVideoForUi &&
                    !isMiniVideoDismissed
                val showBottomBar = currentDestination in listOf("home", "library", "search", "browse", "artist/{artistId}", "album/{albumId}")
                val showNavChrome = showBottomBar && !isNowPlayingVisible && !isInPipMode
                val showBottomMiniPlayer = hasTrackLoaded && currentTrack != null && !showInAppMiniVideo
                val bottomContentPadding = com.example.ecodot.ui.components.AdaptiveMath.computeBottomContentPaddingDp(
                    showNavChrome = showBottomBar,
                    hasMiniPlayer = showBottomMiniPlayer,
                    useNavigationRail = windowInfo.useNavigationRail
                ).dp
                val railInsetStart by animateDpAsState(
                    targetValue = if (showNavChrome && windowInfo.useNavigationRail) 72.dp else 0.dp,
                    animationSpec = tween(180),
                    label = "rail_content_inset"
                )
                val navigateTopTab: (String) -> Unit = { route ->
                    if (route == currentDestination) {
                        when (route) {
                            "search" -> viewModel.triggerSearchFocus()
                            "home" -> viewModel.triggerHomeReset()
                            "library" -> viewModel.triggerLibraryReset()
                        }
                    } else {
                        navController.navigate(route) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                }

                val captureAppBackdrop = liquidGlassEnabled && showNavChrome
                val onOpenSettings = remember(navController) { { navController.navigate("settings") } }
                val onOpenEqualizer = remember { { isEqualizerVisible = true } }
                val onWatchVideo = remember {
                    {
                        isNowPlayingVisible = true
                    }
                }

                val lyricsConfig = remember(
                    lyricsOffsetMs,
                    lyricsStyle,
                    lyricsProvider,
                    lyricsRomanizationEnabled,
                    lyricsRomanizationLanguages
                ) {
                    com.example.ecodot.ui.components.player.LyricsDisplayConfig(
                        offsetMs = lyricsOffsetMs,
                        romanizationEnabled = lyricsRomanizationEnabled,
                        romanizationLanguages = lyricsRomanizationLanguages,
                        style = lyricsStyle,
                        onSelectStyle = { chosen -> viewModel.setLyricsStyle(chosen) },
                        provider = lyricsProvider,
                        onSelectProvider = { chosen -> viewModel.setLyricsProvider(chosen) },
                        onAdjustOffset = { delta -> viewModel.adjustLyricsOffsetMs(delta) },
                        onResetOffset = { viewModel.resetLyricsOffsetMs() }
                    )
                }

                CompositionLocalProvider(
                    LocalHazeState provides appHazeState,
                    com.example.ecodot.ui.components.LocalLiquidGlassEnabled provides liquidGlassEnabled,
                    com.example.ecodot.ui.components.LocalLiquidGlassTint provides liquidGlassTint,
                    com.example.ecodot.ui.theme.LocalWinterSnowEnabled provides winterSnowEnabled,
                    com.example.ecodot.ui.components.LocalBackdrop provides if (captureAppBackdrop) appBackdrop else null,
                    com.example.ecodot.ui.components.LocalTiltState provides deviceTilt,
                    com.example.ecodot.ui.components.LocalWindowInfo provides windowInfo,
                    com.example.ecodot.ui.components.LocalBottomContentPadding provides bottomContentPadding,
                    com.example.ecodot.ui.components.player.LocalLyricsDisplayConfig provides lyricsConfig
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .then(if (captureAppBackdrop) Modifier.layerBackdrop(appBackdrop) else Modifier)
                        ) {

                            // ── Page Content (shifts smoothly right when Navigation Rail is shown) ──
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(start = railInsetStart)
                            ) {
                                NavHost(
                                    navController = navController,
                                    startDestination = "home",
                                    modifier = Modifier.fillMaxSize(),
                                    enterTransition = {
                                        val topLevel = setOf("home", "search", "library")
                                        val isBetweenTopLevel = initialState.destination.route in topLevel && targetState.destination.route in topLevel
                                        if (isBetweenTopLevel) {
                                            fadeIn(animationSpec = tween(160))
                                        } else {
                                            slideIntoContainer(
                                                AnimatedContentTransitionScope.SlideDirection.Start,
                                                animationSpec = tween(250, easing = FastOutSlowInEasing)
                                            ) + fadeIn(animationSpec = tween(200))
                                        }
                                    },
                                    exitTransition = {
                                        val topLevel = setOf("home", "search", "library")
                                        val isBetweenTopLevel = initialState.destination.route in topLevel && targetState.destination.route in topLevel
                                        if (isBetweenTopLevel) {
                                            fadeOut(animationSpec = tween(160))
                                        } else {
                                            slideOutOfContainer(
                                                AnimatedContentTransitionScope.SlideDirection.Start,
                                                animationSpec = tween(250, easing = FastOutSlowInEasing)
                                            ) + fadeOut(animationSpec = tween(200))
                                        }
                                    },
                                    popEnterTransition = {
                                        val topLevel = setOf("home", "search", "library")
                                        val isBetweenTopLevel = initialState.destination.route in topLevel && targetState.destination.route in topLevel
                                        if (isBetweenTopLevel) {
                                            fadeIn(animationSpec = tween(160))
                                        } else {
                                            slideIntoContainer(
                                                AnimatedContentTransitionScope.SlideDirection.End,
                                                animationSpec = tween(250, easing = FastOutSlowInEasing)
                                            ) + fadeIn(animationSpec = tween(200))
                                        }
                                    },
                                    popExitTransition = {
                                        val topLevel = setOf("home", "search", "library")
                                        val isBetweenTopLevel = initialState.destination.route in topLevel && targetState.destination.route in topLevel
                                        if (isBetweenTopLevel) {
                                            fadeOut(animationSpec = tween(160))
                                        } else {
                                            slideOutOfContainer(
                                                AnimatedContentTransitionScope.SlideDirection.End,
                                                animationSpec = tween(250, easing = FastOutSlowInEasing)
                                            ) + fadeOut(animationSpec = tween(200))
                                        }
                                    }
                                ) {
                                    composable("home") {
                                    HomeScreen(
                                        viewModel = viewModel,
                                        navController = navController,
                                        onSettingsClick = onOpenSettings,
                                        onEqualizerClick = onOpenEqualizer,
                                        onWatchVideo = onWatchVideo,
                                        onOpenProfileDrawer = { isProfileDrawerOpen = true },
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                composable("library") {
                                    LibraryScreen(
                                        viewModel = viewModel,
                                        navController = navController,
                                        onEqualizerClick = onOpenEqualizer,
                                        onWatchVideo = onWatchVideo,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                composable("search") {
                                    com.example.ecodot.ui.screens.SearchScreen(
                                        viewModel = viewModel,
                                        navController = navController,
                                        modifier = Modifier.fillMaxSize(),
                                        onEqualizerClick = onOpenEqualizer,
                                        onWatchVideo = onWatchVideo
                                    )
                                }
                                composable("browse") {
                                    com.example.ecodot.ui.screens.BrowseScreen(
                                        viewModel = viewModel,
                                        navController = navController,
                                        onWatchVideo = onWatchVideo,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                composable(
                                    route = "artist/{artistId}",
                                    arguments = listOf(navArgument("artistId") { type = NavType.StringType })
                                ) { backStackEntry ->
                                    val artistId = backStackEntry.arguments?.getString("artistId") ?: ""
                                    com.example.ecodot.ui.screens.ArtistProfileScreen(
                                        artistId = artistId,
                                        musicViewModel = viewModel,
                                        navController = navController,
                                        onWatchVideo = onWatchVideo
                                    )
                                }
                                composable(
                                    route = "album/{albumId}",
                                    arguments = listOf(navArgument("albumId") { type = NavType.StringType })
                                ) { backStackEntry ->
                                    val albumId = backStackEntry.arguments?.getString("albumId") ?: ""
                                    com.example.ecodot.ui.screens.AlbumDetailScreen(
                                        albumId = albumId,
                                        musicViewModel = viewModel,
                                        navController = navController
                                    )
                                }
                                composable("profile") {
                                    com.example.ecodot.ui.screens.ProfileScreen(
                                        viewModel = viewModel,
                                        navController = navController,
                                        onEqualizerClick = { isEqualizerVisible = true },
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                composable("advanced_profile") {
                                    com.example.ecodot.ui.screens.AdvancedProfileScreen(
                                        viewModel = viewModel,
                                        navController = navController,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                composable("friends_jam") {
                                    com.example.ecodot.ui.screens.FriendsJamScreen(
                                        viewModel = viewModel,
                                        navController = navController,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                composable("notifications") {
                                    com.example.ecodot.ui.screens.NotificationsScreen(
                                        viewModel = viewModel,
                                        navController = navController,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                composable("most_played") {
                                    com.example.ecodot.ui.screens.MostPlayedScreen(
                                        viewModel = viewModel,
                                        onBack = { navController.popBackStack() },
                                        onOptionsClick = { track ->
                                            viewModel.playTrack(track)
                                            isNowPlayingVisible = true
                                        },
                                        onArtistClick = { artist ->
                                            if (!artist.artistId.isNullOrBlank()) {
                                                navController.navigate("artist/${artist.artistId}")
                                            } else {
                                                viewModel.performSearch(artist.name)
                                                navController.navigate("search")
                                            }
                                        },
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                composable("recents") {
                                    com.example.ecodot.ui.screens.RecentsScreen(
                                        viewModel = viewModel,
                                        onBack = { navController.popBackStack() },
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                composable("updates") {
                                    com.example.ecodot.ui.screens.UpdatesScreen(
                                        viewModel = viewModel,
                                        onBack = { navController.popBackStack() },
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                composable("settings") {
                                    com.example.ecodot.ui.screens.SettingsScreen(
                                        viewModel = viewModel,
                                        onBack = { navController.popBackStack() },
                                        onEqualizerClick = { isEqualizerVisible = true },
                                        onImportSpotifyClick = { navController.navigate("import_spotify") },
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                composable("import_spotify") {
                                    com.example.ecodot.ui.screens.SpotifyImportScreen(
                                        viewModel = viewModel,
                                        navController = navController
                                    )
                                }
                            }
                        } // end Box (Page Content)
                    } // end Box (layerBackdrop & hazeSource)

                        // ── Adaptive Navigation Rail (Landscape / Unfolded Foldables / Tablets) ──
                        AnimatedVisibility(
                            visible = showNavChrome && windowInfo.useNavigationRail,
                            enter = fadeIn(animationSpec = tween(200)) + slideInHorizontally { -it / 2 },
                            exit = fadeOut(animationSpec = tween(150)) + slideOutHorizontally { -it / 2 },
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .displayCutoutPadding()
                                .navigationBarsPadding()
                        ) {
                            com.example.ecodot.ui.components.SimpNavigationRail(
                                currentRoute = currentDestination,
                                backdrop = if (captureAppBackdrop) appBackdrop else null,
                                onNavigate = navigateTopTab
                            )
                        }

                        // ── Floating Controls Layer (MiniPlayer + Bottom Nav Bar when not in rail mode) ──
                        AnimatedVisibility(
                            visible = showNavChrome,
                            enter = fadeIn(animationSpec = tween(200)),
                            exit = fadeOut(animationSpec = tween(150)),
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(start = railInsetStart)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .displayCutoutPadding()
                                    .navigationBarsPadding(),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                val miniHeight = if (windowInfo.isCompactHeight) 56.dp else 60.dp
                                AnimatedVisibility(
                                    visible = showBottomMiniPlayer,
                                    enter = fadeIn() + slideInVertically { it },
                                    exit = fadeOut() + slideOutVertically { it }
                                ) {
                                    MiniPlayer(
                                        track = currentTrack,
                                        isPlaying = isPlaying,
                                        positionFlow = viewModel.position,
                                        durationFlow = viewModel.duration,
                                        dominantColor = activeThemeSpec.dominantGlowColor,
                                        onTogglePlayback = { viewModel.togglePlayback() },
                                        onSkipNext = { viewModel.skipNext() },
                                        onSkipPrevious = { viewModel.skipPrevious() },
                                        onLike = { viewModel.likeCurrentTrack() },
                                        isLiked = isCurrentTrackLiked,
                                        onClick = { isNowPlayingVisible = true },
                                        onClose = { viewModel.togglePlayback() },
                                        backdrop = if (captureAppBackdrop) appBackdrop else null,
                                        modifier = Modifier
                                            .padding(horizontal = 12.dp)
                                            .padding(bottom = if (windowInfo.useNavigationRail) 8.dp else 6.dp)
                                            .widthIn(max = 520.dp)
                                            .fillMaxWidth()
                                            .height(miniHeight)
                                    )
                                }

                                if (!windowInfo.useNavigationRail) {
                                    SimpBottomNavigationBar(
                                        currentRoute = currentDestination,
                                        backdrop = if (captureAppBackdrop) appBackdrop else null,
                                        onNavigate = navigateTopTab
                                    )
                                }
                            }
                        }

                // ── In-App Movable Mini Video Window ──────────────
                if (showInAppMiniVideo && currentTrack != null) {
                    FloatingMiniVideoOverlay(
                        track = currentTrack!!,
                        controller = mediaController,
                        isPlaying = isPlaying,
                        onTogglePlayback = { viewModel.togglePlayback() },
                        onExpand = { isNowPlayingVisible = true },
                        onClose = { isMiniVideoDismissed = true }
                    )
                }

                // ── Left-Sliding Spotify-Style Profile Drawer ─────
                val isDrawerVisible = isProfileDrawerOpen && !isInPipMode && !showLaunchSplash && !isAuthGateVisible
                ProfileNavigationDrawerOverlay(
                    visible = isDrawerVisible,
                    userProfile = userProfile,
                    username = authSession.username,
                    isGuest = authSession.mode.isGuest,
                    unreadNotificationsCount = unreadNotificationsCount,
                    hasUpdateAvailable = updateStatus is UpdateStatus.Available || updateStatus is UpdateStatus.ReadyToInstall,
                    versionLabel = viewModel.appUpdateManager.currentVersionName,
                    onDismiss = { isProfileDrawerOpen = false },
                    onOpenProfile = { navController.navigate("profile") },
                    onOpenStats = { navController.navigate("most_played") },
                    onOpenRecents = { navController.navigate("recents") },
                    onOpenNotifications = { navController.navigate("notifications") },
                    onOpenUpdates = { navController.navigate("updates") },
                    onOpenSettings = { navController.navigate("settings") }
                )
                if (isDrawerVisible) {
                    BackHandler(enabled = true) {
                        isProfileDrawerOpen = false
                    }
                }

                // ── Full Screen Now Playing overlay ───────────────
                // Notify ViewModel when screen visibility changes
                LaunchedEffect(isNowPlayingVisible) {
                    viewModel.setNowPlayingVisible(isNowPlayingVisible)
                }

                AnimatedVisibility(
                    visible = isNowPlayingVisible,
                    enter = slideInVertically(
                        initialOffsetY = { it },
                        animationSpec = spring(
                            stiffness = Spring.StiffnessMediumLow,
                            dampingRatio = 0.88f
                        )
                    ),
                    exit = slideOutVertically(
                        targetOffsetY = { it },
                        animationSpec = tween(290, easing = FastOutSlowInEasing)
                    ),
                    modifier = Modifier.fillMaxSize()
                ) {
                    val sheetCornerDp by transition.animateDp(
                        transitionSpec = { tween(220, easing = FastOutSlowInEasing) },
                        label = "nowPlayingSheetCorner"
                    ) { state ->
                        if (state == EnterExitState.Visible) 0.dp else 34.dp
                    }
                    val sheetShape = RoundedCornerShape(
                        topStart = sheetCornerDp,
                        topEnd = sheetCornerDp
                    )
                    // Registered inside the overlay after NavHost so LIFO back dispatch closes
                    // the music player on the very first swipe instead of popping screens beneath it.
                    BackHandler(enabled = isNowPlayingVisible) {
                        isNowPlayingVisible = false
                    }
                    NowPlayingScreen(
                        viewModel = viewModel,
                        navController = navController,
                        onBackClick = { isNowPlayingVisible = false },
                        onEqualizerClick = { isEqualizerVisible = true },
                        onWatchVideoClick = { },
                        isFullScreenVisible = false,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                shape = sheetShape
                                clip = sheetCornerDp > 0.dp
                                shadowElevation = if (sheetCornerDp > 0.dp) 24.dp.toPx() else 0f
                            }
                            .then(
                                if (sheetCornerDp > 0.dp) {
                                    Modifier.border(
                                        width = 1.dp,
                                        color = Color.White.copy(alpha = 0.14f),
                                        shape = sheetShape
                                    )
                                } else {
                                    Modifier
                                }
                            )
                    )
                }

                // ── Video Player Overlay (Disabled: unified player handles all video songs) ──
                AnimatedVisibility(
                    visible = false,
                    enter = fadeIn() + slideInVertically(initialOffsetY = { it }),
                    exit = fadeOut() + slideOutVertically(targetOffsetY = { it }),
                    modifier = Modifier.fillMaxSize()
                ) {
                    com.example.ecodot.ui.screens.VideoPlayerScreen(
                        viewModel = viewModel,
                        onClose = { isVideoPlayerVisible = false }
                    )
                }

                // ── Equalizer Overlay ─────────────────────────────
                AnimatedVisibility(
                    visible = isEqualizerVisible,
                    enter = fadeIn() + slideInHorizontally(initialOffsetX = { it }),
                    exit = fadeOut() + slideOutHorizontally(targetOffsetX = { it }),
                    modifier = Modifier.fillMaxSize()
                ) {
                    BackHandler(enabled = isEqualizerVisible) {
                        isEqualizerVisible = false
                    }
                    com.example.ecodot.ui.screens.EqualizerScreen(
                        viewModel = viewModel,
                        onBack = { isEqualizerVisible = false }
                    )
                }

                // ── Floating Offline/Online Banner ───────────────
                AnimatedVisibility(
                    visible = showOfflineBanner,
                    enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
                    exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(top = 16.dp, start = 20.dp, end = 20.dp)
                        .zIndex(999f)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { showOfflineBanner = false }
                            .background(
                                if (isBannerSuccess) {
                                    Color(0xFF0D2C1D).copy(alpha = 0.9f)
                                } else {
                                    Color(0xFF2E1216).copy(alpha = 0.9f)
                                }
                            )
                            .border(
                                width = 1.dp,
                                brush = Brush.horizontalGradient(
                                    colors = if (isBannerSuccess) {
                                        listOf(Color(0xFF1DB954).copy(alpha = 0.6f), Color(0xFF1DB954).copy(alpha = 0.1f))
                                    } else {
                                        listOf(Color(0xFFFF3B30).copy(alpha = 0.6f), Color(0xFFFF3B30).copy(alpha = 0.1f))
                                    }
                                ),
                                shape = RoundedCornerShape(16.dp)
                            )
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = if (isBannerSuccess) SimpIcons.Wifi else SimpIcons.WifiOff,
                                contentDescription = null,
                                tint = if (isBannerSuccess) Color(0xFF1DB954) else Color(0xFFFF3B30),
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = bannerMessage,
                                color = Color.White,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                // In-App Update Reminder & Mandatory Force-Update Gate
                val isUpdateDialogShowing = updateStatus is UpdateStatus.Available ||
                    updateStatus is UpdateStatus.Downloading ||
                    updateStatus is UpdateStatus.ReadyToInstall ||
                    (updateStatus is UpdateStatus.Error && (updateStatus as UpdateStatus.Error).message.isNotEmpty())
                val isMandatoryUpdateShowing = isUpdateDialogShowing &&
                    updateStatus.updateInfoOrNull()?.isMandatory == true
                if (isMandatoryUpdateShowing) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(LocalEcoDotThemeTokens.current.background)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {}
                    )
                }
                if (isUpdateDialogShowing) {
                    UpdateDialog(
                        status = updateStatus,
                        currentVersion = viewModel.appUpdateManager.currentVersionName,
                        onDownloadClick = { info -> viewModel.downloadUpdate(info) },
                        onInstallClick = { file -> viewModel.installUpdate(file) },
                        onDismiss = { viewModel.dismissUpdate() }
                    )
                }

                // Developer Profile & 5-Star GitHub Review Prompt (shows on fresh install / open until rated; "Later" defers 1 day)
                val showAppReviewPrompt by viewModel.showAppReviewPrompt.collectAsState()
                val appReviewRating by viewModel.appReviewRating.collectAsState()
                LaunchedEffect(showLaunchSplash) {
                    if (!showLaunchSplash) {
                        kotlinx.coroutines.delay(850L)
                        com.example.ecodot.notifications.EcoDotNotificationManager.maybePostBuyMeChaiAfterUpdateNotification(
                            context = appContext,
                            versionCode = viewModel.appUpdateManager.currentVersionCode,
                            versionName = viewModel.appUpdateManager.currentVersionName
                        )
                        viewModel.evaluateAppReviewPromptOnLaunch()
                    }
                }
                if (showAppReviewPrompt && !showLaunchSplash && !isAuthGateVisible && !isUpdateDialogShowing && !showDeveloperSupportDialog) {
                    com.example.ecodot.ui.components.DeveloperReviewDialog(
                        initialStars = if (appReviewRating > 0) appReviewRating else 5,
                        onOpenGitHubProfile = {
                            runCatching {
                                startActivity(
                                    Intent(
                                        Intent.ACTION_VIEW,
                                        android.net.Uri.parse(
                                            com.example.ecodot.data.local.prefs.UserPreferencesManager.DEFAULT_GITHUB_PROFILE_URL
                                        )
                                    )
                                )
                            }
                        },
                        onOpenSupport = { showDeveloperSupportDialog = true },
                        onSubmitRating = { stars ->
                            viewModel.submitAppReview(stars)
                            android.widget.Toast.makeText(
                                appContext,
                                "Thanks for $stars★! Opening EcoDot on GitHub ★",
                                android.widget.Toast.LENGTH_SHORT
                            ).show()
                            runCatching {
                                startActivity(
                                    Intent(
                                        Intent.ACTION_VIEW,
                                        android.net.Uri.parse(
                                            com.example.ecodot.data.local.prefs.UserPreferencesManager.DEFAULT_GITHUB_REPO_URL
                                        )
                                    )
                                )
                            }
                        },
                        onLater = { viewModel.deferAppReviewLater() }
                    )
                }
                if (showDeveloperSupportDialog && !showLaunchSplash) {
                    com.example.ecodot.ui.components.DeveloperSupportDialog(
                        onDismiss = { showDeveloperSupportDialog = false }
                    )
                }

                // Mandatory first-launch Sign-In / Sign-Up / Guest gate (preserves all local library data)
                AnimatedVisibility(
                    visible = isAuthGateVisible && !showLaunchSplash,
                    enter = fadeIn(tween(220)),
                    exit = fadeOut(tween(180)),
                    modifier = Modifier
                        .fillMaxSize()
                        .zIndex(1900f)
                ) {
                    com.example.ecodot.ui.screens.AuthGateScreen(
                        isBackendConfigured = authSession.isBackendConfigured,
                        allowDismissAsModal = authSession.mode != com.example.ecodot.domain.model.AuthMode.UNAUTHENTICATED,
                        initialDisplayName = "",
                        initialUsername = authSession.username,
                        initialEmail = authSession.email,
                        onGoogleSignInFirebase = { onResult ->
                            viewModel.signInWithGoogleFirebase(this@MainActivity, onResult)
                        },
                        onEmailAuthFirebase = { name, username, email, password, isSignUp, enable2fa, onResult ->
                            viewModel.signInOrCreateEmailFirebase(name, username, email, password, isSignUp, enable2fa) { res ->
                                res.onSuccess { msg ->
                                    android.widget.Toast.makeText(appContext, msg, android.widget.Toast.LENGTH_LONG).show()
                                }
                                onResult(res)
                            }
                        },
                        onForgotPassword = { email, onResult ->
                            viewModel.sendPasswordResetEmail(email, onResult)
                        },
                        pendingNewDeviceOtp = pendingNewDeviceOtp,
                        onVerifyNewDeviceOtp = { code, onResult ->
                            viewModel.verifyNewDeviceOtp(code, onResult)
                        },
                        onResendNewDeviceOtp = { onResult ->
                            viewModel.resendNewDeviceOtp(onResult)
                        },
                        pendingUsernameSetup = pendingUsernameSetup,
                        onSaveUsername = { newUsername, onResult ->
                            viewModel.saveUsername(newUsername, onResult)
                        },
                        onSkipUsernameSetup = { viewModel.skipUsernameSetup() },
                        onContinueWithGoogleLocalPending = { name, email, enable2fa ->
                            viewModel.completeGoogleLocalPending(name, email, enable2fa)
                        },
                        onContinueAsGuest = { viewModel.continueAsGuest() },
                        onDismiss = { viewModel.dismissAuthGate() }
                    )
                }

                if (isInPipMode) {
                    SystemPipVideoSurface(
                        controller = mediaController,
                        modifier = Modifier
                            .fillMaxSize()
                            .zIndex(3000f)
                    )
                }

                if (showLaunchSplash && !isInPipMode) {
                    EcoDotSplashOverlay(
                        logoStyle = appLogoStyle,
                        onFinished = {
                            hasShownColdSplash = true
                            showLaunchSplash = false
                        },
                        modifier = Modifier.zIndex(2000f)
                    )
                }

            } // end Root Box
        } // end CompositionLocalProvider
            } // end EcoDotTheme
        } // end setContent
    }

    /**
     * Unlocks 120Hz / highest native display refresh rate matching active panel resolution
     * so LTPO / vendor ROMs do not clamp Compose frames to 60Hz.
     */
    @Suppress("DEPRECATION")
    private fun enableHighestRefreshRate() {
        runCatching {
            val activeDisplay = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                display
            } else {
                windowManager.defaultDisplay
            } ?: return
            val currentMode = activeDisplay.mode
            val bestMode = activeDisplay.supportedModes
                .filter { it.physicalWidth == currentMode.physicalWidth && it.physicalHeight == currentMode.physicalHeight }
                .maxByOrNull { it.refreshRate }
                ?: activeDisplay.supportedModes.maxByOrNull { it.refreshRate }
                ?: return

            window.attributes = window.attributes.apply {
                preferredDisplayModeId = bestMode.modeId
                preferredRefreshRate = bestMode.refreshRate
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Dynamic Island Nav Bar
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun DynamicIslandNavBar(
    currentRoute: String?,
    onTabSelected: (String) -> Unit,
    hazeState: HazeState? = null,
    backdrop: Backdrop? = LocalBackdrop.current
) {
    val navItems = listOf(
        Triple("home",    SimpIcons.Home,         "Home"),
        Triple("search",  SimpIcons.Search,       "Search"),
        Triple("library", SimpIcons.LibraryMusic, "Library"),
    )

    val selectedIndex = when (currentRoute) {
        "home" -> 0
        "search" -> 1
        "library" -> 2
        else -> -1
    }

    val navBarShape = RoundedCornerShape(percent = 50)
    val glassEnabled = LocalLiquidGlassEnabled.current
    val glassTint = com.example.ecodot.ui.components.LocalLiquidGlassTint.current
    val primaryAccent = MaterialTheme.colorScheme.primary
    val islandSurfaceModifier = when {
        glassEnabled && backdrop != null -> Modifier.drawBackdrop(
            backdrop = backdrop,
            shape = { navBarShape },
            highlight = {
                Highlight(
                    style = HighlightStyle.Default(angle = 45f),
                    width = 1.dp,
                    alpha = (0.82f * com.example.ecodot.ui.components.liquidGlassSheenScale(glassTint)).coerceAtMost(0.95f)
                )
            },
            effects = {
                vibrancy()
                colorControls(
                    brightness = 0.05f,
                    contrast = 1f,
                    saturation = 1.5f
                )
                blur((6.5.dp * com.example.ecodot.ui.components.liquidGlassBlurScale(glassTint)).toPx())
                if (size.minDimension > 2f) {
                    lens(
                        refractionHeight = size.minDimension / 4f,
                        refractionAmount = size.minDimension / 2f,
                        depthEffect = false
                    )
                }
            },
            onDrawSurface = {
                drawRect(Color.Black.copy(alpha = com.example.ecodot.ui.components.liquidGlassAlpha(0.18f, glassTint)))
            }
        )
        glassEnabled && hazeState != null -> Modifier.hazeEffect(
            state = hazeState,
            style = HazeStyle(
                backgroundColor = Color(0xFF0F1018).copy(alpha = com.example.ecodot.ui.components.liquidGlassAlpha(0.56f, glassTint)),
                tint = HazeDefaults.tint(Color.White.copy(alpha = (0.08f * com.example.ecodot.ui.components.liquidGlassSheenScale(glassTint)).coerceAtMost(0.18f))),
                blurRadius = 18.dp * com.example.ecodot.ui.components.liquidGlassBlurScale(glassTint),
                noiseFactor = 0f
            )
        )
        else -> Modifier.background(Color(0xFF171920))
    }

    Box(
        modifier = Modifier
            .wrapContentSize()
            .shadow(
                elevation = if (glassEnabled) 20.dp else 8.dp,
                shape = navBarShape,
                clip = false,
                ambientColor = Color.Black.copy(alpha = if (glassEnabled) 0.7f else 0.45f),
                spotColor = Color.Black.copy(alpha = if (glassEnabled) 0.95f else 0.7f)
            )
            .clip(navBarShape)
            .then(islandSurfaceModifier)
            .then(
                if (glassEnabled) Modifier
                else Modifier.border(
                    width = 0.75.dp,
                    brush = Brush.linearGradient(
                        colors = listOf(Color(0xFF2B2F3A), Color(0xFF232630))
                    ),
                    shape = navBarShape
                )
            )
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)
        ) {
            // Sliding indicator pill background
            if (selectedIndex != -1) {
                val itemWidth = 60.dp
                val spacing = 6.dp
                val indicatorOffset by animateDpAsState(
                    targetValue = (selectedIndex * (60 + 6)).dp,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessLow
                    ),
                    label = "nav_indicator_offset"
                )

                Box(
                    modifier = Modifier
                        .offset(x = indicatorOffset)
                        .size(width = itemWidth, height = 44.dp)
                        .clip(RoundedCornerShape(percent = 50))
                        .background(primaryAccent.copy(alpha = 0.24f))
                        .border(
                            width = 1.dp,
                            color = primaryAccent.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(percent = 50)
                        )
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                navItems.forEach { (route, icon, label) ->
                    val isSelected = currentRoute == route
                    val scale by animateFloatAsState(
                        targetValue = if (isSelected) 1.12f else 1.0f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMedium
                        ),
                        label = "island_scale"
                    )

                    val iconColor by animateColorAsState(
                        targetValue = if (isSelected) primaryAccent else Color.White.copy(alpha = 0.60f),
                        animationSpec = tween(220),
                        label = "island_icon_color"
                    )

                    Box(
                        modifier = Modifier
                            .size(width = 60.dp, height = 44.dp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { onTabSelected(route) }
                            )
                            .scale(scale),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = label,
                            tint = iconColor,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }
    }
}
