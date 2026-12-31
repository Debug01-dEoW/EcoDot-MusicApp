@file:OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)

package com.example.ecodot.ui.screens
import com.example.ecodot.ui.theme.SimpIcons
import com.example.ecodot.ui.theme.ArrowDropDown
import com.example.ecodot.ui.theme.Check
import com.example.ecodot.ui.theme.Close
import com.example.ecodot.ui.theme.MusicNote
import com.example.ecodot.ui.theme.PlayArrow
import com.example.ecodot.ui.theme.PoppinsFontFamily
import com.example.ecodot.ui.theme.Search

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.snapping.SnapLayoutInfoProvider
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import coil.imageLoader
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.example.ecodot.data.local.entities.Playlist
import com.example.ecodot.data.local.entities.Track
import com.example.ecodot.data.remote.ChartCountry
import com.example.ecodot.data.remote.ChartCountryCatalog
import com.example.ecodot.data.remote.HomeMediaItem
import com.example.ecodot.data.remote.HomeSection
import com.example.ecodot.data.remote.MediaType
import com.example.ecodot.data.remote.MoodCategoryItem
import com.example.ecodot.data.remote.RealHomeData
import com.example.ecodot.util.HomeImagePrefetchPlanner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext
import com.example.ecodot.ui.components.AdaptiveMath
import com.example.ecodot.ui.theme.InterFontFamily
import com.example.ecodot.ui.theme.poppinsFamily
import com.example.ecodot.ui.components.AddToPlaylistDialog
import com.example.ecodot.ui.components.AlbumOptionsBottomSheet
import com.example.ecodot.ui.components.CreatePlaylistBottomSheet
import com.example.ecodot.ui.components.ExplicitBadge
import com.example.ecodot.ui.components.HomeAmbientBackground
import com.example.ecodot.ui.components.HomeArtistCard
import com.example.ecodot.ui.components.HomeBrowseSheet
import com.example.ecodot.ui.components.HomeCreateActionBottomSheet
import com.example.ecodot.ui.components.HomeDiscoverHeroCarousel
import com.example.ecodot.ui.components.HomeFeedShimmer
import com.example.ecodot.ui.components.HomeLiveBadge
import com.example.ecodot.ui.components.LiquidGlassActionPill
import com.example.ecodot.ui.components.LocalLiquidGlassEnabled
import com.example.ecodot.ui.components.LiquidGlassAllChip
import com.example.ecodot.ui.components.LiquidGlassMoodChip
import com.example.ecodot.ui.components.LiquidGlassProfileButton
import com.example.ecodot.ui.components.LocalBottomContentPadding
import com.example.ecodot.ui.components.LocalWindowInfo
import com.example.ecodot.ui.components.PlaylistOptionsBottomSheet
import com.example.ecodot.ui.components.RankedChartRow
import com.example.ecodot.ui.components.RankedVideoChartCard
import com.example.ecodot.ui.components.ResilientHomeImage
import com.example.ecodot.ui.components.SimpQuickPicksRowItem
import com.example.ecodot.ui.components.SimpSectionHeader
import com.example.ecodot.ui.components.TrackOptionsBottomSheet
import com.example.ecodot.ui.components.homeChipStripEdgeFades
import com.example.ecodot.ui.components.homeLiquidGlass
import com.example.ecodot.ui.components.scrolledGlassHeader
import com.example.ecodot.ui.components.ecoMarquee
import com.example.ecodot.ui.theme.LocalEcoDotThemeTokens
import com.example.ecodot.ui.theme.RobotoFontFamily
import com.example.ecodot.ui.theme.animatedCombinedClickable
import com.example.ecodot.ui.viewmodel.Album
import com.example.ecodot.ui.viewmodel.MusicViewModel
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.colorControls
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource

@Composable
fun SimpLazyRow(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp),
    horizontalArrangement: Arrangement.Horizontal = Arrangement.spacedBy(14.dp),
    content: LazyListScope.() -> Unit
) {
    val state = rememberLazyListState()
    val snapLayoutProvider = remember(state) { SnapLayoutInfoProvider(lazyListState = state) }
    val snapFling = rememberSnapFlingBehavior(snapLayoutProvider)
    LazyRow(
        state = state,
        flingBehavior = snapFling,
        contentPadding = contentPadding,
        horizontalArrangement = horizontalArrangement,
        modifier = modifier,
        content = content
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    viewModel: MusicViewModel,
    navController: NavController,
    onSettingsClick: () -> Unit = { navController.navigate("settings") },
    onEqualizerClick: () -> Unit = {},
    onWatchVideo: () -> Unit = {},
    onOpenProfileDrawer: () -> Unit = { navController.navigate("profile") },
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val configuration = LocalConfiguration.current

    val homeSections by viewModel.homeSections.collectAsState()
    val suggestedTracks by viewModel.suggestedTracks.collectAsState()
    val userProfile by viewModel.userProfile.collectAsState()
    val homeAuthSession by viewModel.authSessionState.collectAsState()
    val unreadNotifCount by viewModel.totalUnreadNotificationsCount.collectAsState()
    val recentlyPlayed by viewModel.recentlyPlayed.collectAsState()
    val historyRecommendations by viewModel.historyRecommendations.collectAsState()
    val albums by viewModel.allAlbums.collectAsState()
    val onRepeatTracks by viewModel.onRepeatTracks.collectAsState()
    val moodTracks by viewModel.moodRecommendedTracks.collectAsState()

    val currentTrack by viewModel.currentTrack.collectAsState()
    val isPlaying by viewModel.isPlaying.collectAsState()

    val realMusicVideos by viewModel.realMusicVideos.collectAsState()
    val selectedCountry by viewModel.selectedHomeCountry.collectAsState()
    val dynamicFeed by viewModel.dynamicFeedContext.collectAsState()
    val countryVideoCharts by viewModel.countryVideoCharts.collectAsState()
    val topChartArtists by viewModel.topChartArtists.collectAsState()
    val topArtistChannelIds by viewModel.topArtistChannelIds.collectAsState()
    val chartPodcasts by viewModel.chartPodcasts.collectAsState()
    val isChartLoading by viewModel.isChartLoading.collectAsState()

    val isHomeLoading by viewModel.isHomeLoading.collectAsState()
    val isHomeRefreshing by viewModel.isHomeRefreshing.collectAsState()
    val isHomePaginating by viewModel.isHomePaginating.collectAsState()
    val homeContinuation by viewModel.homeContinuation.collectAsState()
    val homeBackgroundUrl by viewModel.homeBackgroundUrl.collectAsState()
    val homeHeroColor by viewModel.homeHeroColor.collectAsState()
    val homeMoodsData by viewModel.homeMoodsData.collectAsState()

    var selectedMood by remember { mutableStateOf<String?>(null) }
    var isMoodExpanded by remember { mutableStateOf(false) }
    var isCountryDropdownOpen by remember { mutableStateOf(false) }

    var showCreateActionSheet by remember { mutableStateOf(false) }
    var showCreatePlaylistSheet by remember { mutableStateOf(false) }
    var longPressedTrack by remember { mutableStateOf<Track?>(null) }
    var longPressedAlbum by remember { mutableStateOf<Album?>(null) }
    var longPressedPlaylist by remember { mutableStateOf<Playlist?>(null) }
    var showPlaylistPicker by remember { mutableStateOf<Track?>(null) }
    var ringtoneClipperTrack by remember { mutableStateOf<Track?>(null) }
    var showPlayerStyleSheet by remember { mutableStateOf(false) }

    val listState = rememberLazyListState()
    val chipScrollState = rememberScrollState()
    val pullToRefreshState = rememberPullToRefreshState()

    // Proactively prefetch upcoming shelf artwork ahead of vertical scroll into Coil's shared cache.
    val prefetchedUrls = remember { HashSet<String>() }
    val homeImageLoader = remember(context) { context.imageLoader }
    val prefetchSizePx = remember(density) { with(density) { 180.dp.roundToPx() } }
    val prefetchBuckets = remember(
        selectedMood,
        suggestedTracks,
        homeSections,
        realMusicVideos,
        countryVideoCharts,
        topChartArtists,
        chartPodcasts,
        recentlyPlayed,
        onRepeatTracks,
        albums,
        moodTracks
    ) {
        buildList {
            if (selectedMood == null) {
                if (suggestedTracks.isNotEmpty()) {
                    add(suggestedTracks.take(20).map { it.albumArtUri })
                }
                homeSections.forEach { sec ->
                    if (sec.items.isNotEmpty()) {
                        add(sec.items.take(12).map { it.thumbnailUrl })
                    }
                }
                if (realMusicVideos.isNotEmpty()) {
                    add(realMusicVideos.take(10).map { it.thumbnailUrl })
                }
                if (countryVideoCharts.isNotEmpty()) {
                    add(countryVideoCharts.take(10).map { it.thumbnailUrl })
                }
                if (topChartArtists.isNotEmpty()) {
                    add(topChartArtists.take(18).map { it.third })
                }
                if (chartPodcasts.isNotEmpty()) {
                    add(chartPodcasts.take(12).map { it.thumbnailUrl })
                }
                if (recentlyPlayed.isNotEmpty()) {
                    add(recentlyPlayed.take(12).map { it.albumArtUri })
                }
                if (onRepeatTracks.isNotEmpty()) {
                    add(onRepeatTracks.take(12).map { it.albumArtUri })
                }
                if (albums.isNotEmpty()) {
                    add(albums.take(12).map { it.artUri })
                }
            } else {
                if (moodTracks.isNotEmpty()) {
                    add(moodTracks.take(16).map { it.albumArtUri })
                }
                homeSections.forEach { sec ->
                    if (sec.items.isNotEmpty()) {
                        add(sec.items.take(12).map { it.thumbnailUrl })
                    }
                }
            }
        }
    }

    LaunchedEffect(listState, prefetchBuckets) {
        if (prefetchBuckets.isEmpty()) return@LaunchedEffect
        snapshotFlow { listState.firstVisibleItemIndex }
            .distinctUntilChanged()
            .collect { firstVisibleIdx ->
                if (prefetchedUrls.size > 240) {
                    prefetchedUrls.clear()
                }
                val urlsToEnqueue = HomeImagePrefetchPlanner.nextUrlsToPrefetch(
                    orderedBuckets = prefetchBuckets,
                    firstVisibleItemIndex = firstVisibleIdx,
                    alreadyPrefetchedUrls = prefetchedUrls,
                    headerItemOffset = 1,
                    lookaheadBuckets = 2,
                    maxUrlsPerBatch = 16
                )
                if (urlsToEnqueue.isNotEmpty()) {
                    urlsToEnqueue.forEach { prefetchedUrls.add(it) }
                    withContext(Dispatchers.IO) {
                        urlsToEnqueue.forEach { url ->
                            val request = ImageRequest.Builder(context)
                                .data(url)
                                .size(prefetchSizePx, prefetchSizePx)
                                .memoryCachePolicy(CachePolicy.ENABLED)
                                .diskCachePolicy(CachePolicy.ENABLED)
                                .build()
                            homeImageLoader.enqueue(request)
                        }
                    }
                }
            }
    }

    // Capture scrolling Home feed into a local sibling LayerBackdrop (strict sibling to top header, never nested in appBackdrop)
    val liquidGlassEnabled = LocalLiquidGlassEnabled.current
    val homeFeedLayer = rememberLayerBackdrop()
    val homeFeedBackdrop: com.kyant.backdrop.Backdrop? = if (liquidGlassEnabled) homeFeedLayer else null
    val homeHeaderHazeState = remember { HazeState() }
    var topAppBarHeightPx by remember { mutableIntStateOf(0) }
    var fireworksBurstTrigger by remember {
        mutableIntStateOf(
            if (com.example.ecodot.ui.components.NewYearCelebrationMath.resolvePhase(System.currentTimeMillis()) ==
                com.example.ecodot.ui.components.NewYearPhase.CELEBRATION
            ) 1 else 0
        )
    }

    val atTop by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset < 12
        }
    }

    val shouldPaginate by remember(homeContinuation, isHomePaginating, selectedMood) {
        derivedStateOf {
            !homeContinuation.isNullOrBlank() &&
                !isHomePaginating &&
                selectedMood == null &&
                listState.layoutInfo.totalItemsCount > 0 &&
                (listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1) >=
                (listState.layoutInfo.totalItemsCount - 2)
        }
    }

    LaunchedEffect(shouldPaginate) {
        if (shouldPaginate) {
            viewModel.loadMoreHomeContent()
        }
    }

    // Re-tapping Home bottom tab scrolls to top, or refreshes YouTube feed when already at top (SimpMusic behavior)
    LaunchedEffect(Unit) {
        viewModel.homeResetEvent.collect {
            if (listState.firstVisibleItemIndex > 1 || listState.firstVisibleItemScrollOffset > 80) {
                listState.animateScrollToItem(0)
            } else {
                viewModel.refreshHomeContent(forceFreshSeed = true, isPullToRefresh = true)
            }
        }
    }

    BackHandler(
        enabled = isMoodExpanded ||
            isCountryDropdownOpen ||
            showCreateActionSheet ||
            showCreatePlaylistSheet
    ) {
        when {
            showCreatePlaylistSheet -> showCreatePlaylistSheet = false
            showCreateActionSheet -> showCreateActionSheet = false
            isCountryDropdownOpen -> isCountryDropdownOpen = false
            isMoodExpanded -> isMoodExpanded = false
        }
    }

    val appVersionName = remember(context) {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "1.0"
        }.getOrDefault("1.0")
    }

    val resolvedSelectedCountry = remember(selectedCountry) {
        ChartCountryCatalog.resolve(selectedCountry)
    }
    val popularChartCountries = remember {
        ChartCountryCatalog.popularCountries
    }

    val moodOptions = remember {
        listOf("Relax", "Sleep", "Energize", "Sad", "Romance", "Feel good", "Workout", "Party", "Commute", "Focus")
    }

    val windowInfo = LocalWindowInfo.current
    val bottomPad = LocalBottomContentPadding.current
    val contentAvailWidthDp = if (windowInfo.useNavigationRail) (windowInfo.widthDp - 72f) else windowInfo.widthDp
    val gridRowWidth = AdaptiveMath.computeHorizontalGridColumnWidth(
        availableWidthDp = contentAvailWidthDp,
        maxItemWidthDp = 360f
    ).dp
    val quickPicksRows = AdaptiveMath.computeQuickPicksRows(windowInfo.heightDp, windowInfo.isLandscape)
    val quickPicksHeight = if (quickPicksRows <= 2) 128.dp else 252.dp
    val compactShelfRows = AdaptiveMath.computeCompactShelfRows(windowInfo.heightDp, windowInfo.isLandscape)
    val moodGridHeight = if (compactShelfRows <= 2) 122.dp else 184.dp
    val rankedGridHeight = if (compactShelfRows <= 2) 142.dp else 214.dp

    val (topShelf, discoverShelf, remainingShelves) = remember(homeSections) {
        val top = homeSections.firstOrNull {
            it.items.isNotEmpty() && !it.title.contains("Quick pick", ignoreCase = true)
        }
        val disc = homeSections.firstOrNull { sec ->
            sec != top &&
                !sec.title.contains("Quick pick", ignoreCase = true) &&
                sec.items.size >= 4 &&
                sec.moreBrowseId == null &&
                sec.items.all { it.type == MediaType.TRACK && it.aspectRatio <= 1.1f }
        }
        val rest = homeSections.filter { sec ->
            sec != top &&
                sec != disc &&
                !sec.title.contains("Quick pick", ignoreCase = true) &&
                sec.items.isNotEmpty()
        }
        Triple(top, disc, rest)
    }

    val navigateToBrowse: (
        String,
        String?,
        String?,
        String?,
        List<HomeMediaItem>,
        String?,
        String?
    ) -> Unit = remember(viewModel, navController) {
        { title, strap, bId, bParams, seedItems, query, moodFilter ->
            viewModel.openBrowsePage(
                title = title,
                strapline = strap,
                browseId = bId,
                params = bParams,
                initialItems = seedItems,
                fallbackQuery = query ?: title,
                moodFilterName = moodFilter
            )
            navController.navigate("browse")
        }
    }

    val tokens = LocalEcoDotThemeTokens.current
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(tokens.background)
    ) {
        // ── 1. Ambient Glow + PullToRefresh + LazyColumn ──
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (liquidGlassEnabled) Modifier.hazeSource(homeHeaderHazeState) else Modifier)
                .then(if (liquidGlassEnabled) Modifier.layerBackdrop(homeFeedLayer) else Modifier)
        ) {
            HomeAmbientBackground(
                activeMood = selectedMood,
                heroColor = homeHeroColor,
                headerImageUrl = homeBackgroundUrl
            )

            PullToRefreshBox(
                state = pullToRefreshState,
                isRefreshing = isHomeRefreshing,
                onRefresh = {
                    viewModel.refreshHomeContent(forceFreshSeed = true, isPullToRefresh = true)
                },
                modifier = Modifier.fillMaxSize(),
                indicator = {
                    PullToRefreshDefaults.Indicator(
                        state = pullToRefreshState,
                        isRefreshing = isHomeRefreshing,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = with(density) { topAppBarHeightPx.toDp() } + 4.dp),
                        containerColor = tokens.surfaceElevated,
                        color = tokens.accent
                    )
                }
            ) {
                if (isHomeLoading && homeSections.isEmpty()) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Spacer(
                            modifier = Modifier.height(
                                with(density) { topAppBarHeightPx.toDp() }.coerceAtLeast(if (windowInfo.isCompactHeight) 60.dp else 72.dp)
                            )
                        )
                        HomeFeedShimmer()
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .displayCutoutPadding(),
                        contentPadding = PaddingValues(bottom = bottomPad)
                    ) {
                        item(key = "header_spacer", contentType = "spacer") {
                            val minBarHeight = if (windowInfo.isCompactHeight) 60.dp else 70.dp
                            Spacer(
                                modifier = Modifier.height(
                                    with(density) { topAppBarHeightPx.toDp() }.coerceAtLeast(minBarHeight)
                                )
                            )
                        }

                        item(key = "new_year_countdown_strip", contentType = "new_year_strip") {
                            com.example.ecodot.ui.components.NewYearCountdownStrip(
                                enabled = com.example.ecodot.ui.theme.LocalWinterSnowEnabled.current,
                                onMidnightOrReplayBurst = { fireworksBurstTrigger += 1 }
                            )
                        }

                        if (selectedMood != null) {
                            val mood = selectedMood!!
                            renderMoodHomeFeed(
                                mood = mood,
                                moodTracks = moodTracks,
                                homeSections = homeSections,
                                currentTrack = currentTrack,
                                isPlaying = isPlaying,
                                gridRowWidth = gridRowWidth,
                                quickPicksRows = quickPicksRows,
                                quickPicksHeight = quickPicksHeight,
                                viewModel = viewModel,
                                navController = navController,
                                onWatchVideo = onWatchVideo,
                                onLongPressTrack = { longPressedTrack = it },
                                onLongPressAlbum = { longPressedAlbum = it },
                                onLongPressPlaylist = { longPressedPlaylist = it }
                            )
                        } else {
                            // ── ALL MODE: Full SimpMusic Homepage Experience ──

                                // 0. Live Global Festival / Country / Day-of-Week Dynamic Moment Card
                                item(key = "dynamic_moment_card", contentType = "dynamic_moment") {
                                    DynamicFeedHeroBanner(
                                        context = dynamicFeed,
                                        onPlayMixClick = {
                                            viewModel.performSearch(
                                                query = dynamicFeed.recommendedQuery,
                                                saveToHistory = false
                                            )
                                            navController.navigate("search")
                                        },
                                        onCountryClick = { isCountryDropdownOpen = true },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 8.dp)
                                    )
                                }

                                // 1. Featured Top Shelf (with header avatar, strapline & More / Play all)
                                item(key = "featured_top_shelf", contentType = "shelf_row") {
                                    val eyebrow = topShelf?.strapline ?: "A BACKGROUND SCORE TO YOUR LOVE STORY"
                                    val title = topShelf?.title ?: "Romance Right Now"
                                    val shelfItems = topShelf?.items ?: getDefaultRomanceItems()
                                    val showMoreButton = topShelf?.moreBrowseId != null || shelfItems.any { it.type != MediaType.TRACK }

                                    SimpSectionHeader(
                                        eyebrow = eyebrow,
                                        title = title,
                                        avatarUrl = topShelf?.thumbnailUrl,
                                        topPadding = 6.dp,
                                        actionText = when {
                                            showMoreButton -> "More"
                                            topShelf?.playAllPlaylistId != null || shelfItems.any { it.type == MediaType.TRACK } -> "Play all"
                                            else -> null
                                        },
                                        onHeaderClick = {
                                            navigateToBrowse(
                                                title,
                                                eyebrow,
                                                topShelf?.moreBrowseId,
                                                topShelf?.moreParams,
                                                shelfItems,
                                                title,
                                                null
                                            )
                                        },
                                        onActionClick = {
                                            if (showMoreButton) {
                                                navigateToBrowse(
                                                    title,
                                                    eyebrow,
                                                    topShelf?.moreBrowseId,
                                                    topShelf?.moreParams,
                                                    shelfItems,
                                                    title,
                                                    null
                                                )
                                            } else {
                                                playMediaItemsAsQueue(shelfItems, viewModel)
                                            }
                                        }
                                    )

                                    RenderHomeShelfRow(
                                        items = shelfItems,
                                        keyPrefix = "top",
                                        viewModel = viewModel,
                                        navController = navController,
                                        onWatchVideo = onWatchVideo,
                                        onLongPressTrack = { longPressedTrack = it },
                                        onLongPressAlbum = { longPressedAlbum = it },
                                        onLongPressPlaylist = { longPressedPlaylist = it }
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                }

                                // 2. Quick Picks (4-Row Column-Snapping Grid with Play All & Track Options)
                                if (suggestedTracks.isNotEmpty()) {
                                    item(key = "quick_picks_section", contentType = "quick_picks_grid") {
                                        val qpGridState = rememberLazyGridState()
                                        val qpProvider = remember(qpGridState) {
                                            SnapLayoutInfoProvider(
                                                lazyGridState = qpGridState,
                                                snapPosition = SnapPosition.Start
                                            )
                                        }
                                        val qpSnapFling = rememberSnapFlingBehavior(qpProvider)
                                        SimpSectionHeader(
                                            eyebrow = "LET'S START WITH A RADIO",
                                            title = "Quick picks",
                                            actionText = "Play all",
                                            onActionClick = { viewModel.playQueue(suggestedTracks, startIndex = 0) }
                                        )

                                        LazyHorizontalGrid(
                                            rows = GridCells.Fixed(quickPicksRows),
                                            state = qpGridState,
                                            flingBehavior = qpSnapFling,
                                            modifier = Modifier.height(quickPicksHeight),
                                            contentPadding = PaddingValues(horizontal = 16.dp),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            items(
                                                items = suggestedTracks.take(20),
                                                key = { "qp_${it.id}" },
                                                contentType = { "qp_row" }
                                            ) { track ->
                                                SimpQuickPicksRowItem(
                                                    track = track,
                                                    isPlaying = isPlaying && currentTrack?.id == track.id,
                                                    itemWidth = gridRowWidth,
                                                    onClick = { viewModel.playTrack(track) },
                                                    onLongClick = { longPressedTrack = track },
                                                    onAddToQueue = { viewModel.addToQueue(track) }
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(14.dp))
                                    }
                                }

                                // 3. Centered Hero Discover Carousel (SimpMusic HomeDiscoverSection)
                                item(key = "discover_hero_carousel", contentType = "hero_carousel") {
                                    val discoverTitle = discoverShelf?.title ?: "Your daily discover"
                                    val discoverEyebrow = discoverShelf?.strapline ?: "HANDPICKED RADIO FOR YOU"
                                    val discoverItems = remember(discoverShelf, historyRecommendations, suggestedTracks) {
                                        when {
                                            discoverShelf != null -> discoverShelf.items.take(10)
                                            historyRecommendations.isNotEmpty() -> historyRecommendations.take(8).map { it.toHomeMediaItem() }
                                            else -> suggestedTracks.drop(4).take(8).map { it.toHomeMediaItem() }
                                        }
                                    }
                                    if (discoverItems.isNotEmpty()) {
                                        SimpSectionHeader(
                                            eyebrow = discoverEyebrow,
                                            title = discoverTitle,
                                            actionText = "Play all",
                                            onActionClick = { playMediaItemsAsQueue(discoverItems, viewModel) }
                                        )
                                        HomeDiscoverHeroCarousel(
                                            items = discoverItems,
                                            onItemClick = { item -> handleMediaItemClick(item, viewModel, navController, onWatchVideo) },
                                            onItemLongClick = { item ->
                                                handleMediaItemLongClick(
                                                    item = item,
                                                    onTrackLongPress = { longPressedTrack = it },
                                                    onAlbumLongPress = { longPressedAlbum = it },
                                                    onPlaylistLongPress = { longPressedPlaylist = it }
                                                )
                                            }
                                        )
                                        Spacer(modifier = Modifier.height(14.dp))
                                    }
                                }

                                // 4. Trending Music Videos (16:9 Widescreen Carousel with LIVE & MV Badges)
                                item(key = "music_video_section", contentType = "video_row") {
                                    SimpSectionHeader(
                                        eyebrow = "WATCH IN FULLSCREEN",
                                        title = "Music video",
                                        actionText = "More",
                                        onActionClick = {
                                            navigateToBrowse(
                                                "Trending Music Videos",
                                                "ON SCREEN NOW",
                                                null,
                                                null,
                                                realMusicVideos,
                                                "$selectedCountry Trending Music",
                                                null
                                            )
                                        }
                                    )

                                    SimpLazyRow(
                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                                    ) {
                                        items(
                                            items = realMusicVideos,
                                            key = { "mv_${it.id}_${it.title}" },
                                            contentType = { "video_card" }
                                        ) { video ->
                                            MusicVideoCard(
                                                video = video,
                                                onClick = { playAsVideo(video, viewModel, onWatchVideo) },
                                                onLongClick = {
                                                    longPressedTrack = video.toTrack(isVideo = true)
                                                }
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(16.dp))
                                }

                                // 5. Dynamic Remote YouTube Music Shelves (Listen Again, New Releases, Mixes, Artists)
                                remainingShelves.forEachIndexed { secIdx, section ->
                                    item(key = "home_real_sec_${section.title}_$secIdx", contentType = "shelf_row") {
                                        val moreBrowseId = section.moreBrowseId
                                        val showMore = moreBrowseId != null || section.items.any { it.type != MediaType.TRACK }
                                        val actionLabel = when {
                                            showMore -> "More"
                                            section.items.all { it.type == MediaType.TRACK } -> "Play all"
                                            else -> null
                                        }
                                        SimpSectionHeader(
                                            eyebrow = section.strapline,
                                            title = section.title,
                                            avatarUrl = section.thumbnailUrl,
                                            actionText = actionLabel,
                                            onHeaderClick = section.channelId?.let { chId ->
                                                { navController.navigate("artist/$chId") }
                                            } ?: {
                                                navigateToBrowse(
                                                    section.title,
                                                    section.strapline,
                                                    moreBrowseId,
                                                    section.moreParams,
                                                    section.items,
                                                    section.title,
                                                    null
                                                )
                                            },
                                            onActionClick = actionLabel?.let {
                                                {
                                                    if (showMore) {
                                                        navigateToBrowse(
                                                            section.title,
                                                            section.strapline,
                                                            moreBrowseId,
                                                            section.moreParams,
                                                            section.items,
                                                            section.title,
                                                            null
                                                        )
                                                    } else {
                                                        playMediaItemsAsQueue(section.items, viewModel)
                                                    }
                                                }
                                            }
                                        )

                                        RenderHomeShelfRow(
                                            items = section.items,
                                            keyPrefix = "sec_$secIdx",
                                            viewModel = viewModel,
                                            navController = navController,
                                            onWatchVideo = onWatchVideo,
                                            onLongPressTrack = { longPressedTrack = it },
                                            onLongPressAlbum = { longPressedAlbum = it },
                                            onLongPressPlaylist = { longPressedPlaylist = it }
                                        )
                                        Spacer(modifier = Modifier.height(14.dp))
                                    }
                                }

                                // 6. Moods & Moments (3-Row Horizontal Grid matching SimpMusic)
                                item(key = "moods_moments_grid", contentType = "mood_grid") {
                                    val moodGridState = rememberLazyGridState()
                                    val moodProvider = remember(moodGridState) { SnapLayoutInfoProvider(moodGridState) }
                                    val moodSnap = rememberSnapFlingBehavior(moodProvider)
                                    val moodCards = remember(homeMoodsData) {
                                        if (homeMoodsData.moodsAndMoments.isNotEmpty()) {
                                            homeMoodsData.moodsAndMoments
                                        } else {
                                            getFallbackMoodCategoryItems()
                                        }
                                    }

                                    SimpSectionHeader(
                                        eyebrow = "LET'S PICK A PLAYLIST FOR YOU",
                                        title = "Moods & moments"
                                    )

                                    LazyHorizontalGrid(
                                        rows = GridCells.Fixed(compactShelfRows),
                                        state = moodGridState,
                                        flingBehavior = moodSnap,
                                        modifier = Modifier.height(moodGridHeight),
                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        items(
                                            items = moodCards,
                                            key = { "mm_${it.title}_${it.params}" },
                                            contentType = { "mood_pill" }
                                        ) { cat ->
                                            val matchingHomeMood = moodOptions.firstOrNull {
                                                it.equals(cat.title, ignoreCase = true) ||
                                                    (cat.title.equals("Running", true) && it == "Workout")
                                            }
                                            MoodPillCard(
                                                title = cat.title,
                                                accentColor = Color(cat.stripeColor),
                                                modifier = Modifier.width(156.dp),
                                                onClick = {
                                                    navigateToBrowse(
                                                        cat.title,
                                                        "MOODS & MOMENTS",
                                                        cat.params.takeIf { it.isNotBlank() }?.let { cat.browseId },
                                                        cat.params.takeIf { it.isNotBlank() },
                                                        emptyList(),
                                                        "${cat.title} music",
                                                        matchingHomeMood
                                                    )
                                                }
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(16.dp))
                                }

                                // 7. Genres (3-Row Horizontal Grid matching SimpMusic)
                                item(key = "genres_grid", contentType = "mood_grid") {
                                    val genreGridState = rememberLazyGridState()
                                    val genreProvider = remember(genreGridState) { SnapLayoutInfoProvider(genreGridState) }
                                    val genreSnap = rememberSnapFlingBehavior(genreProvider)
                                    val genreCards = remember(homeMoodsData) {
                                        if (homeMoodsData.genres.isNotEmpty()) {
                                            homeMoodsData.genres
                                        } else {
                                            RealHomeData.getRealGenres().map { (label, color) ->
                                                MoodCategoryItem(
                                                    title = label,
                                                    params = "",
                                                    stripeColor = (color.alpha * 255).toLong().shl(24) or
                                                        (color.red * 255).toLong().shl(16) or
                                                        (color.green * 255).toLong().shl(8) or
                                                        (color.blue * 255).toLong()
                                                )
                                            }
                                        }
                                    }

                                    SimpSectionHeader(title = "Genres")

                                    LazyHorizontalGrid(
                                        rows = GridCells.Fixed(compactShelfRows),
                                        state = genreGridState,
                                        flingBehavior = genreSnap,
                                        modifier = Modifier.height(moodGridHeight),
                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        items(
                                            items = genreCards,
                                            key = { "genre_${it.title}_${it.params}" },
                                            contentType = { "mood_pill" }
                                        ) { cat ->
                                            MoodPillCard(
                                                title = cat.title,
                                                accentColor = Color(cat.stripeColor),
                                                modifier = Modifier.width(164.dp),
                                                onClick = {
                                                    navigateToBrowse(
                                                        cat.title,
                                                        "GENRE",
                                                        cat.params.takeIf { it.isNotBlank() }?.let { cat.browseId },
                                                        cat.params.takeIf { it.isNotBlank() },
                                                        emptyList(),
                                                        "${cat.title} hits music",
                                                        null
                                                    )
                                                }
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(18.dp))
                                }

                                // 8. Chart Header & Full Regional Country Picker
                                item(key = "chart_section", contentType = "chart_header") {
                                    SimpSectionHeader(
                                        eyebrow = "REGIONAL TOP CHARTS & FEED",
                                        title = "Chart",
                                        actionText = "All ${ChartCountryCatalog.countries.size} countries",
                                        onActionClick = { isCountryDropdownOpen = true }
                                    )

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .height(40.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    Brush.horizontalGradient(
                                                        colors = listOf(
                                                            tokens.accent.copy(alpha = 0.20f),
                                                            tokens.surfaceElevated
                                                        )
                                                    )
                                                )
                                                .clickable { isCountryDropdownOpen = true }
                                                .padding(start = 14.dp, end = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = resolvedSelectedCountry.flagEmoji,
                                                fontSize = 15.sp
                                            )
                                            Text(
                                                text = resolvedSelectedCountry.name,
                                                style = MaterialTheme.typography.labelLarge.copy(
                                                    fontSize = 13.5.sp,
                                                    fontWeight = FontWeight.SemiBold
                                                ),
                                                color = tokens.textPrimary
                                            )
                                            Text(
                                                text = if (resolvedSelectedCountry.glCode == "ZZ") "Global" else resolvedSelectedCountry.glCode,
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontSize = 10.5.sp,
                                                    fontWeight = FontWeight.Medium
                                                ),
                                                color = tokens.accent
                                            )
                                            Icon(
                                                imageVector = SimpIcons.ArrowDropDown,
                                                contentDescription = "Select country",
                                                tint = tokens.textSecondary,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }

                                        if (isChartLoading) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(18.dp),
                                                strokeWidth = 2.dp,
                                                color = tokens.accent
                                            )
                                        } else {
                                            Text(
                                                text = if (resolvedSelectedCountry.glCode == "ZZ") {
                                                    "Worldwide charts"
                                                } else {
                                                    "Charts + Home feed"
                                                },
                                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
                                                color = tokens.textMuted,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(10.dp))

                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        items(
                                            items = popularChartCountries,
                                            key = { "quick_country_${it.glCode}" }
                                        ) { country ->
                                            val isSelected = country.name.equals(resolvedSelectedCountry.name, ignoreCase = true)
                                            Row(
                                                modifier = Modifier
                                                    .height(32.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        if (isSelected) tokens.accent.copy(alpha = 0.24f)
                                                        else tokens.surfaceElevated.copy(alpha = 0.72f)
                                                    )
                                                    .clickable {
                                                        viewModel.loadHomeContentForCountry(country.name, reloadFeed = true)
                                                    }
                                                    .padding(horizontal = 12.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                                            ) {
                                                Text(text = country.flagEmoji, fontSize = 13.sp)
                                                Text(
                                                    text = country.name,
                                                    style = MaterialTheme.typography.labelMedium.copy(
                                                        fontSize = 12.sp,
                                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                                                    ),
                                                    color = if (isSelected) tokens.accent else tokens.textSecondary
                                                )
                                            }
                                        }
                                        item(key = "more_countries_chip") {
                                            Row(
                                                modifier = Modifier
                                                    .height(32.dp)
                                                    .clip(CircleShape)
                                                    .background(tokens.surfaceElevated.copy(alpha = 0.85f))
                                                    .clickable { isCountryDropdownOpen = true }
                                                    .padding(horizontal = 12.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Icon(
                                                    imageVector = SimpIcons.Search,
                                                    contentDescription = null,
                                                    tint = tokens.textSecondary,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                                Text(
                                                    text = "More...",
                                                    style = MaterialTheme.typography.labelMedium.copy(
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.Medium
                                                    ),
                                                    color = tokens.textPrimary
                                                )
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(12.dp))
                                }

                                // 9. Ranked Video Charts (1, 2, 3...)
                                item(key = "video_charts", contentType = "video_row") {
                                    SimpSectionHeader(title = "Video charts")
                                    SimpLazyRow(
                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                                    ) {
                                        itemsIndexed(
                                            items = countryVideoCharts,
                                            key = { idx, it -> "vchart_${idx}_${it.id}" }
                                        ) { idx, item ->
                                            RankedVideoChartCard(
                                                video = item,
                                                rank = idx + 1,
                                                onClick = { playAsVideo(item, viewModel, onWatchVideo) }
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(16.dp))
                                }

                                // 10. Top Artists (3-Row Horizontal Ranked Grid matching ItemArtistChart)
                                item(key = "top_artists_section", contentType = "ranked_grid") {
                                    val artistGridState = rememberLazyGridState()
                                    val artistProvider = remember(artistGridState) {
                                        SnapLayoutInfoProvider(artistGridState, SnapPosition.Start)
                                    }
                                    val artistSnap = rememberSnapFlingBehavior(artistProvider)
                                    SimpSectionHeader(title = "Top artists")

                                    LazyHorizontalGrid(
                                        rows = GridCells.Fixed(compactShelfRows),
                                        state = artistGridState,
                                        flingBehavior = artistSnap,
                                        modifier = Modifier.height(rankedGridHeight),
                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        itemsIndexed(
                                            items = topChartArtists,
                                            key = { idx, artist -> "artist_chart_${idx}_${artist.first}" },
                                            contentType = { _, _ -> "ranked_row" }
                                        ) { idx, (name, subs, thumb) ->
                                            RankedChartRow(
                                                rank = "${idx + 1}",
                                                title = name,
                                                subtitle = subs,
                                                thumbnailUrl = thumb,
                                                isCircularThumbnail = true,
                                                itemWidth = gridRowWidth,
                                                onClick = {
                                                    val channelId = topArtistChannelIds[name]
                                                    if (!channelId.isNullOrBlank()) {
                                                        navController.navigate("artist/$channelId")
                                                    } else {
                                                        viewModel.performSearch(name, type = "Artists", saveToHistory = true)
                                                        navController.navigate("search")
                                                    }
                                                }
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(14.dp))
                                }

                                // 11. Weekly Top Podcast Shows (3-Row Horizontal Ranked Grid)
                                if (chartPodcasts.isNotEmpty()) {
                                    item(key = "weekly_top_podcasts", contentType = "ranked_grid") {
                                        val podGridState = rememberLazyGridState()
                                        val podSnap = rememberSnapFlingBehavior(
                                            SnapLayoutInfoProvider(podGridState, SnapPosition.Start)
                                        )
                                        SimpSectionHeader(title = "Weekly top podcast shows")

                                        LazyHorizontalGrid(
                                            rows = GridCells.Fixed(compactShelfRows),
                                            state = podGridState,
                                            flingBehavior = podSnap,
                                            modifier = Modifier.height(rankedGridHeight),
                                            contentPadding = PaddingValues(horizontal = 16.dp),
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            itemsIndexed(
                                                items = chartPodcasts,
                                                key = { idx, pod -> "pod_${idx}_${pod.title}" }
                                            ) { idx, pod ->
                                                RankedChartRow(
                                                    rank = pod.rank.ifBlank { "${idx + 1}" },
                                                    title = pod.title,
                                                    subtitle = pod.host,
                                                    thumbnailUrl = pod.thumbnailUrl,
                                                    isCircularThumbnail = false,
                                                    itemWidth = gridRowWidth,
                                                    onClick = {
                                                        navigateToBrowse(
                                                            pod.title,
                                                            "PODCAST SHOW",
                                                            pod.browseId.takeIf { it.isNotBlank() },
                                                            null,
                                                            emptyList(),
                                                            pod.title,
                                                            null
                                                        )
                                                    }
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(16.dp))
                                    }
                                }

                                // 12. Local Library Personal Shelves (Recently Played, On Repeat, Saved Albums)
                                if (recentlyPlayed.isNotEmpty()) {
                                    item(key = "recently_played_shelf", contentType = "local_shelf") {
                                        SimpSectionHeader(
                                            eyebrow = "LISTEN AGAIN",
                                            title = "Recently Played",
                                            actionText = "Play all",
                                            onActionClick = { viewModel.playQueue(recentlyPlayed, startIndex = 0) }
                                        )
                                        SimpLazyRow {
                                            items(recentlyPlayed.take(15), key = { "rec_${it.id}" }, contentType = { "track_card" }) { track ->
                                                HomeTrackCard(
                                                    track = track,
                                                    isPlaying = isPlaying && currentTrack?.id == track.id,
                                                    onClick = { viewModel.playTrack(track) },
                                                    onLongClick = { longPressedTrack = track }
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(16.dp))
                                    }
                                }

                                if (onRepeatTracks.isNotEmpty()) {
                                    item(key = "on_repeat_shelf", contentType = "local_shelf") {
                                        SimpSectionHeader(
                                            eyebrow = "HEAVY ROTATION",
                                            title = "Your On Repeat Mix",
                                            actionText = "Play all",
                                            onActionClick = { viewModel.playQueue(onRepeatTracks, startIndex = 0) }
                                        )
                                        SimpLazyRow {
                                            items(onRepeatTracks.take(15), key = { "repeat_${it.id}" }, contentType = { "track_card" }) { track ->
                                                HomeTrackCard(
                                                    track = track,
                                                    isPlaying = isPlaying && currentTrack?.id == track.id,
                                                    onClick = { viewModel.playTrack(track) },
                                                    onLongClick = { longPressedTrack = track }
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(16.dp))
                                    }
                                }

                                if (albums.isNotEmpty()) {
                                    item(key = "albums_shelf", contentType = "local_shelf") {
                                        SimpSectionHeader(title = "Albums in Library")
                                        SimpLazyRow {
                                            items(albums.take(15), key = { "album_${it.id}_${it.title}" }, contentType = { "album_card" }) { album ->
                                                HomeAlbumCard(
                                                    album = album,
                                                    onClick = { album.id?.let { id -> navController.navigate("album/$id") } },
                                                    onLongClick = { longPressedAlbum = album }
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(16.dp))
                                    }
                                }

                                // 13. Pagination Spinner (End of Home Continuation)
                                if (isHomePaginating) {
                                    item(key = "home_paginating_spinner") {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 20.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(26.dp),
                                                strokeWidth = 2.5.dp,
                                                color = tokens.accent
                                            )
                                        }
                                    }
                                }

                                // 14. End-of-page Credit Footer
                                item(key = "home_footer") {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 24.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            text = "© 2026 EcoDot v$appVersionName",
                                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                                            color = Color.White.copy(alpha = 0.45f)
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = "Made by Debug01-dEoW aka Deep",
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.SemiBold
                                            ),
                                            color = Color.White.copy(alpha = 0.62f),
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(50))
                                                .clickable {
                                                    runCatching {
                                                        context.startActivity(
                                                            android.content.Intent(
                                                                android.content.Intent.ACTION_VIEW,
                                                                android.net.Uri.parse(
                                                                    com.example.ecodot.data.local.prefs.UserPreferencesManager.DEFAULT_GITHUB_PROFILE_URL
                                                                )
                                                            )
                                                        )
                                                    }
                                                }
                                                .padding(horizontal = 10.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

            com.example.ecodot.ui.components.HomeSnowfallOverlay(
                enabled = com.example.ecodot.ui.theme.LocalWinterSnowEnabled.current
            )

            com.example.ecodot.ui.components.NewYearFireworksOverlay(
                enabled = com.example.ecodot.ui.theme.LocalWinterSnowEnabled.current,
                burstTrigger = fireworksBurstTrigger
            )
        }

        // ── 2. Floating Liquid Glass Top Header (Stable chips + crossfading frosted backdrop behind) ──
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .onGloballyPositioned { coords ->
                    topAppBarHeightPx = coords.size.height
                }
        ) {
            val headerBlurProgress by androidx.compose.animation.core.animateFloatAsState(
                targetValue = if (!atTop) 1f else 0f,
                animationSpec = tween(220),
                label = "home_header_blur_progress"
            )
            if (headerBlurProgress > 0.01f) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .scrolledGlassHeader(
                            backdrop = homeFeedBackdrop,
                            hazeState = homeHeaderHazeState,
                            progress = headerBlurProgress
                        )
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .displayCutoutPadding()
                    .padding(bottom = 8.dp)
            ) {
                Spacer(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.statusBars)
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(if (windowInfo.isCompactHeight) 44.dp else 48.dp)
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LiquidGlassProfileButton(
                        userProfile = userProfile,
                        username = homeAuthSession.username,
                        isGuest = homeAuthSession.mode.isGuest,
                        unreadNotificationsCount = unreadNotifCount,
                        backdrop = homeFeedBackdrop,
                        onOpenProfile = { navController.navigate("profile") },
                        onOpenNotifications = { navController.navigate("notifications") },
                        onRefreshFeed = {
                            viewModel.refreshHomeContent(forceFreshSeed = true, isPullToRefresh = true)
                        },
                        onCheckUpdates = { viewModel.checkForUpdates(force = true) },
                        onOpenSettings = onSettingsClick,
                        onOpenDrawer = onOpenProfileDrawer
                    )

                    Spacer(modifier = Modifier.width(8.dp))

                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .homeChipStripEdgeFades(
                                width = 26.dp,
                                start = { if (chipScrollState.canScrollBackward) 1f else 0f },
                                end = { if (chipScrollState.canScrollForward) 1f else 0f }
                            )
                            .horizontalScroll(chipScrollState),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LiquidGlassAllChip(
                            isSelected = selectedMood == null,
                            isLoading = (isHomeLoading || isHomeRefreshing) && selectedMood == null,
                            backdrop = homeFeedBackdrop,
                            onClick = {
                                selectedMood = null
                                isMoodExpanded = false
                                viewModel.setHomeMood(null)
                            }
                        )

                        LiquidGlassMoodChip(
                            selectedMood = selectedMood,
                            isExpanded = isMoodExpanded,
                            isLoading = (isHomeLoading || isHomeRefreshing) && selectedMood != null,
                            options = moodOptions,
                            backdrop = homeFeedBackdrop,
                            onExpandChange = { isMoodExpanded = it },
                            onSelectMood = { mood ->
                                selectedMood = mood
                                isMoodExpanded = false
                                viewModel.setHomeMood(mood)
                            }
                        )
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    LiquidGlassActionPill(
                        backdrop = homeFeedBackdrop,
                        onCreateClick = { showCreateActionSheet = true },
                        onSettingsClick = onSettingsClick
                    )
                }
            }
        }

        // ── 3. Interactive Sheets (Create, Mood/Genre/More Browser, Track/Album/Playlist Options) ──
        if (showCreateActionSheet) {
            HomeCreateActionBottomSheet(
                onDismiss = { showCreateActionSheet = false },
                onCreatePlaylist = { showCreatePlaylistSheet = true },
                onInviteFriendsJam = { navController.navigate("friends_jam") },
                onShuffleQuickPicks = {
                    if (suggestedTracks.isNotEmpty()) {
                        viewModel.playQueue(suggestedTracks.shuffled(), startIndex = 0)
                    }
                },
                onRefreshFeed = {
                    viewModel.refreshHomeContent(forceFreshSeed = true, isPullToRefresh = true)
                }
            )
        }

        if (isCountryDropdownOpen) {
            CountryPickerModalSheet(
                selectedCountry = resolvedSelectedCountry,
                onSelectCountry = { chosen ->
                    isCountryDropdownOpen = false
                    viewModel.loadHomeContentForCountry(chosen.name, reloadFeed = true)
                },
                onDismiss = { isCountryDropdownOpen = false }
            )
        }

        if (showCreatePlaylistSheet) {
            CreatePlaylistBottomSheet(
                onDismiss = { showCreatePlaylistSheet = false },
                onCreate = { name, _, _ ->
                    viewModel.createPlaylist(name)
                    showCreatePlaylistSheet = false
                }
            )
        }

        val hasTrackModalOpen = longPressedTrack != null ||
            longPressedAlbum != null ||
            longPressedPlaylist != null ||
            showPlaylistPicker != null ||
            ringtoneClipperTrack != null ||
            showPlayerStyleSheet

        HomeBrowseSheetHost(
            viewModel = viewModel,
            navController = navController,
            backHandlerEnabled = !hasTrackModalOpen,
            onWatchVideo = onWatchVideo,
            onApplyMoodFilter = { mood ->
                selectedMood = mood
                isMoodExpanded = false
                viewModel.setHomeMood(mood)
            },
            onTrackLongPress = { longPressedTrack = it },
            onAlbumLongPress = { longPressedAlbum = it },
            onPlaylistLongPress = { longPressedPlaylist = it }
        )

        HomeTrackOverlaySheetsHost(
            viewModel = viewModel,
            navController = navController,
            onWatchVideo = onWatchVideo,
            onEqualizerClick = onEqualizerClick,
            longPressedTrack = longPressedTrack,
            onDismissTrack = { longPressedTrack = null },
            longPressedAlbum = longPressedAlbum,
            onDismissAlbum = { longPressedAlbum = null },
            longPressedPlaylist = longPressedPlaylist,
            onDismissPlaylist = { longPressedPlaylist = null },
            showPlaylistPicker = showPlaylistPicker,
            onDismissPlaylistPicker = { showPlaylistPicker = null },
            onOpenPlaylistPicker = { showPlaylistPicker = it },
            ringtoneClipperTrack = ringtoneClipperTrack,
            onDismissRingtoneClipper = { ringtoneClipperTrack = null },
            onOpenRingtoneClipper = { ringtoneClipperTrack = it },
            showPlayerStyleSheet = showPlayerStyleSheet,
            onDismissPlayerStyleSheet = { showPlayerStyleSheet = false },
            onOpenPlayerStyleSheet = { showPlayerStyleSheet = true }
        )
    }
}

@Composable
private fun HomeBrowseSheetHost(
    viewModel: MusicViewModel,
    navController: NavController,
    backHandlerEnabled: Boolean,
    onWatchVideo: () -> Unit,
    onApplyMoodFilter: (String) -> Unit,
    onTrackLongPress: (Track) -> Unit,
    onAlbumLongPress: (Album) -> Unit,
    onPlaylistLongPress: (Playlist) -> Unit
) {
    val browseSheetState by viewModel.browseSheetState.collectAsState()

    BackHandler(enabled = browseSheetState.isVisible && backHandlerEnabled) {
        viewModel.dismissBrowseSheet()
    }

    HomeBrowseSheet(
        state = browseSheetState,
        onDismiss = { viewModel.dismissBrowseSheet() },
        onApplyMoodFilter = onApplyMoodFilter,
        onItemClick = { item ->
            viewModel.dismissBrowseSheet()
            handleMediaItemClick(item, viewModel, navController, onWatchVideo)
        },
        onItemLongClick = { item ->
            handleMediaItemLongClick(
                item = item,
                onTrackLongPress = onTrackLongPress,
                onAlbumLongPress = onAlbumLongPress,
                onPlaylistLongPress = onPlaylistLongPress
            )
        }
    )
}

@Composable
private fun HomeTrackOverlaySheetsHost(
    viewModel: MusicViewModel,
    navController: NavController,
    onWatchVideo: () -> Unit,
    onEqualizerClick: () -> Unit,
    longPressedTrack: Track?,
    onDismissTrack: () -> Unit,
    longPressedAlbum: Album?,
    onDismissAlbum: () -> Unit,
    longPressedPlaylist: Playlist?,
    onDismissPlaylist: () -> Unit,
    showPlaylistPicker: Track?,
    onDismissPlaylistPicker: () -> Unit,
    onOpenPlaylistPicker: (Track) -> Unit,
    ringtoneClipperTrack: Track?,
    onDismissRingtoneClipper: () -> Unit,
    onOpenRingtoneClipper: (Track) -> Unit,
    showPlayerStyleSheet: Boolean,
    onDismissPlayerStyleSheet: () -> Unit,
    onOpenPlayerStyleSheet: () -> Unit
) {
    val hasAnySheet = showPlaylistPicker != null ||
        ringtoneClipperTrack != null ||
        showPlayerStyleSheet

    BackHandler(enabled = hasAnySheet) {
        when {
            showPlaylistPicker != null -> onDismissPlaylistPicker()
            ringtoneClipperTrack != null -> onDismissRingtoneClipper()
            showPlayerStyleSheet -> onDismissPlayerStyleSheet()
        }
    }

    longPressedTrack?.let { track ->
        val downloadedTrackIds by viewModel.downloadedTrackIds.collectAsState()
        val likedTrackIds by viewModel.likedTrackIds.collectAsState()
        val downloadProgressMap by viewModel.downloadProgress.collectAsState()
        val currentTrack by viewModel.currentTrack.collectAsState()
        val isVideoMode by viewModel.isVideoMode.collectAsState()
        val sleepTimerRemaining by viewModel.sleepTimerRemaining.collectAsState()

        val isDownloaded = track.id in downloadedTrackIds
        val downloadProgress = downloadProgressMap[track.id]
        val isLiked = track.id in likedTrackIds
        val isActiveTrack = currentTrack?.id == track.id
        val trackInVideoMode = isActiveTrack && (isVideoMode || viewModel.isTrackVideo(track))
        val isInQueue = remember(track.id) { viewModel.playbackQueue.value.any { it.id == track.id } }

        TrackOptionsBottomSheet(
            track = track,
            onDismiss = onDismissTrack,
            onPlayNow = { viewModel.playTrack(track) },
            onPlayNext = { viewModel.playNext(track) },
            onAddToQueue = { viewModel.addToQueue(track) },
            onRemoveFromQueue = if (isInQueue) { { viewModel.removeTrackFromQueue(track) } } else null,
            onGoToAlbum = {
                onDismissTrack()
                if (track.album.isNotBlank() && !track.albumId.isNullOrEmpty()) {
                    navController.navigate("album/${track.albumId}")
                } else if (track.album.isNotBlank()) {
                    viewModel.performSearch(track.album)
                    navController.navigate("search")
                }
            },
            onGoToArtist = {
                onDismissTrack()
                if (!track.artistId.isNullOrEmpty()) {
                    navController.navigate("artist/${track.artistId}")
                } else if (track.artist.isNotBlank()) {
                    viewModel.performSearch(track.artist)
                    navController.navigate("search")
                }
            },
            isDownloaded = isDownloaded,
            downloadProgress = downloadProgress,
            onDownload = { viewModel.downloadTrack(track) },
            onDeleteDownload = { viewModel.deleteDownload(track) },
            isLiked = isLiked,
            onLikeToggle = { viewModel.toggleTrackLike(track) },
            onAddToPlaylist = {
                onDismissTrack()
                onOpenPlaylistPicker(track)
            },
            onSetSleepTimer = { viewModel.setSleepTimer(it) },
            onSetSleepTimerAtEndOfTrack = { viewModel.setSleepTimerAtEndOfTrack() },
            onCancelSleepTimer = { viewModel.cancelSleepTimer() },
            sleepTimerRemaining = sleepTimerRemaining,
            isVideoMode = trackInVideoMode,
            onSwitchPlayerStyle = onOpenPlayerStyleSheet,
            onEqualizerClick = onEqualizerClick,
            onSetAsRingtone = { onOpenRingtoneClipper(track) }
        )
    }

    ringtoneClipperTrack?.let { track ->
        com.example.ecodot.ui.components.RingtoneClipperBottomSheet(
            track = track,
            viewModel = viewModel,
            onDismiss = onDismissRingtoneClipper
        )
    }

    if (showPlayerStyleSheet) {
        val playerStyle by viewModel.playerStyle.collectAsState()
        com.example.ecodot.ui.components.player.PlayerStyleBottomSheet(
            currentStyle = playerStyle,
            accentColor = LocalEcoDotThemeTokens.current.accent,
            onStyleSelected = { viewModel.setPlayerStyle(it) },
            onDismiss = onDismissPlayerStyleSheet
        )
    }

    longPressedAlbum?.let { album ->
        val savedAlbums by viewModel.allAlbums.collectAsState()
        val isSaved = savedAlbums.any { saved ->
            (!saved.id.isNullOrBlank() && !album.id.isNullOrBlank() && saved.id.equals(album.id, ignoreCase = true)) ||
                saved.title.equals(album.title, ignoreCase = true)
        }

        AlbumOptionsBottomSheet(
            albumTitle = album.title,
            albumArtist = album.artist,
            albumArtUri = album.artUri,
            isSaved = isSaved,
            onDismiss = onDismissAlbum,
            onPlayAlbum = {
                if (album.tracks.isNotEmpty()) {
                    viewModel.playQueue(album.tracks, startIndex = 0)
                } else {
                    album.id?.let { navController.navigate("album/$it") }
                }
            },
            onSaveToggle = {
                if (isSaved) {
                    viewModel.unsaveAlbum(album.tracks, albumId = album.id, title = album.title)
                } else {
                    viewModel.saveAlbum(
                        tracks = album.tracks,
                        albumId = album.id,
                        title = album.title,
                        artist = album.artist,
                        artUri = album.artUri
                    )
                }
            },
            onGoToArtist = {
                onDismissAlbum()
                val artistTrack = album.tracks.firstOrNull()
                if (artistTrack != null && !artistTrack.artistId.isNullOrEmpty()) {
                    navController.navigate("artist/${artistTrack.artistId}")
                } else {
                    viewModel.performSearch(album.artist)
                    navController.navigate("search")
                }
            }
        )
    }

    longPressedPlaylist?.let { playlist ->
        val tracksFlow = remember(playlist.id) { viewModel.getTracksInPlaylistFlow(playlist.id) }
        val tracks by tracksFlow.collectAsState(initial = emptyList())
        val isCustom = playlist.name != "Liked Songs" && playlist.name != "Downloads" && !playlist.name.startsWith("Daily")

        PlaylistOptionsBottomSheet(
            playlistName = playlist.name,
            playlistCoverUri = playlist.coverArtUri ?: tracks.firstOrNull()?.albumArtUri,
            isCustom = isCustom,
            onDismiss = onDismissPlaylist,
            onPlayPlaylist = {
                if (tracks.isNotEmpty()) viewModel.playQueue(tracks, startIndex = 0)
            },
            onAddToQueue = { if (tracks.isNotEmpty()) viewModel.addTracksToQueue(tracks) },
            onEditPlaylist = {
                onDismissPlaylist()
                navController.navigate("library")
            },
            onDeletePlaylist = {
                onDismissPlaylist()
                viewModel.deletePlaylist(playlist)
            }
        )
    }

    showPlaylistPicker?.let { track ->
        val playlists by viewModel.allPlaylists.collectAsState()
        AddToPlaylistDialog(
            track = track,
            playlists = playlists,
            onDismiss = onDismissPlaylistPicker,
            onPlaylistSelected = { playlist ->
                viewModel.addTrackToPlaylist(playlist.id, track)
                onDismissPlaylistPicker()
            },
            onCreatePlaylist = { name -> viewModel.createPlaylist(name) }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
private fun LazyListScope.renderMoodHomeFeed(
    mood: String,
    moodTracks: List<Track>,
    homeSections: List<HomeSection>,
    currentTrack: Track?,
    isPlaying: Boolean,
    gridRowWidth: Dp,
    quickPicksRows: Int,
    quickPicksHeight: Dp,
    viewModel: MusicViewModel,
    navController: NavController,
    onWatchVideo: () -> Unit,
    onLongPressTrack: (Track) -> Unit,
    onLongPressAlbum: (Album) -> Unit,
    onLongPressPlaylist: (Playlist) -> Unit
) {
    val moodEyebrow = when (mood.lowercase()) {
        "relax" -> "FOR RELAXING"
        "workout" -> "FOR WORKOUT"
        "focus" -> "FOR FOCUS & STUDY"
        "energize" -> "FOR HIGH ENERGY"
        "chill" -> "FOR CHILLING OUT"
        "feel good" -> "FEEL GOOD VIBES"
        "romance" -> "ROMANTIC MOMENTS"
        "sleep" -> "FOR DEEP SLEEP"
        "party" -> "PARTY TIME"
        "commute" -> "ON THE COMMUTE"
        "sad" -> "EMOTIONAL & REFLECTIVE"
        else -> "FOR YOU • ${mood.uppercase()}"
    }

    item(key = "mood_shelf_1_$mood") {
        val shelfTitle = when (mood.lowercase()) {
            "relax" -> "Deep focus"
            "workout" -> "Gym Motivation"
            "focus" -> "Productivity Beats"
            "energize" -> "Electric Pulse"
            "chill" -> "Lo-Fi Lounge"
            "feel good" -> "Pure Happiness"
            "romance" -> "Love Ballads"
            "party" -> "Club Anthems"
            else -> "$mood Essentials"
        }
        val shelfItems = getCuratedMoodItems(mood, 1)
        SimpSectionHeader(
            eyebrow = moodEyebrow,
            title = shelfTitle,
            topPadding = 6.dp,
            actionText = "Play all",
            onActionClick = { playMediaItemsAsQueue(shelfItems, viewModel) }
        )
        RenderHomeShelfRow(
            items = shelfItems,
            keyPrefix = "m1_$mood",
            viewModel = viewModel,
            navController = navController,
            onWatchVideo = onWatchVideo,
            onLongPressTrack = onLongPressTrack,
            onLongPressAlbum = onLongPressAlbum,
            onLongPressPlaylist = onLongPressPlaylist
        )
        Spacer(modifier = Modifier.height(12.dp))
    }

    if (moodTracks.isNotEmpty()) {
        item(key = "mood_quick_picks_$mood") {
            val moodGridState = rememberLazyGridState()
            val moodSnap = rememberSnapFlingBehavior(
                SnapLayoutInfoProvider(moodGridState, SnapPosition.Start)
            )
            SimpSectionHeader(
                eyebrow = "LET'S START WITH A RADIO",
                title = "Quick picks",
                actionText = "Play all",
                onActionClick = { viewModel.playQueue(moodTracks, startIndex = 0) }
            )
            LazyHorizontalGrid(
                rows = GridCells.Fixed(quickPicksRows),
                state = moodGridState,
                flingBehavior = moodSnap,
                modifier = Modifier.height(quickPicksHeight),
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(moodTracks.take(16), key = { "mood_qp_${it.id}" }) { track ->
                    SimpQuickPicksRowItem(
                        track = track,
                        isPlaying = isPlaying && currentTrack?.id == track.id,
                        itemWidth = gridRowWidth,
                        onClick = { viewModel.playTrack(track) },
                        onLongClick = { onLongPressTrack(track) },
                        onAddToQueue = { viewModel.addToQueue(track) }
                    )
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
        }
    }

    homeSections.forEachIndexed { index, section ->
        if (section.items.isNotEmpty()) {
            item(key = "remote_mood_sec_${section.title}_$index") {
                val showMore = section.moreBrowseId != null || section.items.any { it.type != MediaType.TRACK }
                SimpSectionHeader(
                    eyebrow = section.strapline,
                    title = section.title,
                    avatarUrl = section.thumbnailUrl,
                    actionText = if (showMore) "More" else null,
                    onActionClick = if (showMore) {
                        {
                            viewModel.openBrowsePage(
                                title = section.title,
                                strapline = section.strapline,
                                browseId = section.moreBrowseId,
                                params = section.moreParams,
                                initialItems = section.items,
                                fallbackQuery = "${section.title} $mood",
                                moodFilterName = mood
                            )
                            navController.navigate("browse")
                        }
                    } else null
                )
                RenderHomeShelfRow(
                    items = section.items,
                    keyPrefix = "rmood_$index",
                    viewModel = viewModel,
                    navController = navController,
                    onWatchVideo = onWatchVideo,
                    onLongPressTrack = onLongPressTrack,
                    onLongPressAlbum = onLongPressAlbum,
                    onLongPressPlaylist = onLongPressPlaylist
                )
                Spacer(modifier = Modifier.height(14.dp))
            }
        }
    }
}

@Composable
private fun RenderHomeShelfRow(
    items: List<HomeMediaItem>,
    keyPrefix: String,
    viewModel: MusicViewModel,
    navController: NavController,
    onWatchVideo: () -> Unit,
    onLongPressTrack: (Track) -> Unit,
    onLongPressAlbum: (Album) -> Unit,
    onLongPressPlaylist: (Playlist) -> Unit
) {
    SimpLazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        itemsIndexed(
            items = items,
            key = { idx, it -> "${keyPrefix}_${idx}_${it.id}" },
            contentType = { _, it -> it.type }
        ) { _, item ->
            when {
                item.type == MediaType.ARTIST -> {
                    HomeArtistCard(
                        item = item,
                        onClick = { handleMediaItemClick(item, viewModel, navController, onWatchVideo) }
                    )
                }
                item.type == MediaType.TRACK && item.aspectRatio > 1.2f -> {
                    MusicVideoCard(
                        video = item,
                        onClick = { playAsVideo(item, viewModel, onWatchVideo) },
                        onLongClick = { onLongPressTrack(item.toTrack(isVideo = true)) }
                    )
                }
                else -> {
                    SimpMusicCard(
                        item = item,
                        onClick = { handleMediaItemClick(item, viewModel, navController, onWatchVideo) },
                        onLongClick = {
                            handleMediaItemLongClick(
                                item = item,
                                onTrackLongPress = onLongPressTrack,
                                onAlbumLongPress = onLongPressAlbum,
                                onPlaylistLongPress = onLongPressPlaylist
                            )
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun SimpMusicCard(
    item: HomeMediaItem,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(16.dp)
    val cardSize = if (LocalWindowInfo.current.isCompactHeight) 118.dp else 148.dp
    val tokens = LocalEcoDotThemeTokens.current
    Column(
        modifier = modifier
            .width(cardSize)
            .homeCardPressGesture(onClick = onClick, onLongClick = onLongClick)
            .padding(bottom = 2.dp)
    ) {
        Box(
            modifier = Modifier
                .size(cardSize)
                .clip(shape)
                .background(tokens.surface)
        ) {
            ResilientHomeImage(
                url = item.thumbnailUrl,
                contentDescription = item.title,
                fallbackLabel = item.title,
                requestWidth = 450,
                requestHeight = 450,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.34f)),
                            startY = 120f
                        )
                    )
            )

            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.66f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = SimpIcons.PlayArrow,
                    contentDescription = "Play",
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = item.title,
            style = MaterialTheme.typography.titleSmall.copy(
                fontFamily = PoppinsFontFamily,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Medium,
                lineHeight = 18.sp,
                letterSpacing = (-0.05).sp
            ),
            color = tokens.textPrimary,
            maxLines = 1,
            modifier = Modifier.fillMaxWidth().ecoMarquee()
        )
        if (item.subtitle.isNotBlank() || item.isExplicit) {
            Spacer(modifier = Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (item.isExplicit) {
                    ExplicitBadge(modifier = Modifier.padding(end = 5.dp))
                }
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
    }
}

@Composable
fun MusicVideoCard(
    video: HomeMediaItem,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    isPlaying: Boolean = false,
    modifier: Modifier = Modifier
) {
    val tokens = LocalEcoDotThemeTokens.current
    Column(
        modifier = modifier
            .width(254.dp)
            .homeCardPressGesture(onClick = onClick, onLongClick = onLongClick)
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
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.36f))
                        )
                    )
            )

            if (video.isLive) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                ) {
                    HomeLiveBadge()
                }
            }

            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(9.dp)
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.68f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = SimpIcons.PlayArrow,
                    contentDescription = "Play Video",
                    tint = Color.White,
                    modifier = Modifier.size(21.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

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

@Composable
fun MoodPillCard(
    title: String,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalEcoDotThemeTokens.current
    val pillShape = RoundedCornerShape(8.dp)
    Row(
        modifier = modifier
            .height(54.dp)
            .clip(pillShape)
            .background(tokens.surfaceElevated)
            .clickable(onClick = onClick)
            .padding(end = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(7.dp)
                .fillMaxHeight()
                .background(accentColor)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall.copy(
                fontFamily = PoppinsFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 13.5.sp,
                letterSpacing = (-0.05).sp
            ),
            color = tokens.textPrimary,
            maxLines = 1,
            modifier = Modifier.ecoMarquee()
        )
    }
}

@Composable
fun HomeTrackCard(
    track: Track,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    isPlaying: Boolean = false
) {
    val tokens = LocalEcoDotThemeTokens.current
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier = Modifier
            .width(146.dp)
            .homeCardPressGesture(onClick = onClick, onLongClick = onLongClick)
            .padding(bottom = 2.dp)
    ) {
        Box(
            modifier = Modifier
                .size(146.dp)
                .clip(shape)
                .background(tokens.surface)
                .then(
                    if (isPlaying) Modifier.border(1.dp, tokens.accent.copy(alpha = 0.75f), shape)
                    else Modifier
                )
        ) {
            ResilientHomeImage(
                url = track.albumArtUri,
                contentDescription = track.title,
                fallbackLabel = track.title,
                requestWidth = 450,
                requestHeight = 450,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.30f)),
                            startY = 120f
                        )
                    )
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = track.title,
            style = MaterialTheme.typography.titleSmall.copy(
                fontFamily = PoppinsFontFamily,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Medium,
                lineHeight = 18.sp,
                letterSpacing = (-0.05).sp
            ),
            color = if (isPlaying) tokens.accent else tokens.textPrimary,
            maxLines = 1,
            modifier = Modifier.fillMaxWidth().ecoMarquee()
        )
        Spacer(modifier = Modifier.height(2.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (track.isExplicit || track.title.contains("explicit", true) || track.album.contains("explicit", true)) {
                ExplicitBadge(modifier = Modifier.padding(end = 4.dp))
            }
            Text(
                text = track.artist,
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

@Composable
fun HomeAlbumCard(
    album: Album,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val tokens = LocalEcoDotThemeTokens.current
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier = Modifier
            .width(146.dp)
            .homeCardPressGesture(onClick = onClick, onLongClick = onLongClick)
            .padding(bottom = 2.dp)
    ) {
        Box(
            modifier = Modifier
                .size(146.dp)
                .clip(shape)
                .background(tokens.surface)
        ) {
            ResilientHomeImage(
                url = album.artUri,
                contentDescription = album.title,
                fallbackLabel = album.title,
                requestWidth = 450,
                requestHeight = 450,
                modifier = Modifier.fillMaxSize()
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = album.title,
            style = MaterialTheme.typography.titleSmall.copy(
                fontFamily = PoppinsFontFamily,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Medium,
                lineHeight = 18.sp,
                letterSpacing = (-0.05).sp
            ),
            color = tokens.textPrimary,
            maxLines = 1,
            modifier = Modifier.fillMaxWidth().ecoMarquee()
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = album.artist,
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

private fun Track.toHomeMediaItem(): HomeMediaItem =
    HomeMediaItem(
        id = id,
        title = title,
        subtitle = listOfNotNull(
            artist.takeIf { it.isNotBlank() },
            album.takeIf { it.isNotBlank() && !it.equals("Unknown", true) && !it.equals("YouTube Video", true) }
        ).joinToString(" • "),
        thumbnailUrl = albumArtUri ?: "https://i.ytimg.com/vi/$id/hqdefault.jpg",
        type = MediaType.TRACK,
        isExplicit = isExplicit,
        aspectRatio = if (path.startsWith("ytvideo://")) 16f / 9f else 1f,
        artistId = artistId
    )

private fun HomeMediaItem.toTrack(isVideo: Boolean = aspectRatio > 1.2f): Track =
    Track(
        id = id,
        title = title,
        artist = subtitle.split("•").firstOrNull()?.trim().takeUnless { it.isNullOrBlank() } ?: "YouTube Music",
        album = if (isVideo) "YouTube Video" else "",
        albumArtUri = thumbnailUrl.ifBlank { "https://i.ytimg.com/vi/$id/hqdefault.jpg" },
        duration = 0,
        path = if (isVideo) "ytvideo://$id" else "https://www.youtube.com/watch?v=$id",
        isYouTube = true,
        artistId = artistId,
        isExplicit = isExplicit
    )

@Composable
private fun Modifier.homeCardPressGesture(
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null
): Modifier {
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.975f else 1f,
        animationSpec = spring(dampingRatio = 1.0f, stiffness = 620f),
        label = "home_card_scale"
    )
    return this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .combinedClickable(
            interactionSource = interactionSource,
            indication = androidx.compose.material3.ripple(),
            onClick = onClick,
            onLongClick = onLongClick?.let { callback ->
                {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    callback()
                }
            }
        )
}

private fun playAsVideo(item: HomeMediaItem, viewModel: MusicViewModel, onWatchVideo: () -> Unit) {
    viewModel.playTrack(item.toTrack(isVideo = true), isVideo = true)
    onWatchVideo()
}

private fun playMediaItemsAsQueue(items: List<HomeMediaItem>, viewModel: MusicViewModel) {
    val tracks = items.filter { it.type == MediaType.TRACK }.map { it.toTrack(isVideo = it.aspectRatio > 1.2f) }
    if (tracks.isNotEmpty()) {
        viewModel.playQueue(tracks, startIndex = 0)
    }
}

private fun handleMediaItemClick(
    item: HomeMediaItem,
    viewModel: MusicViewModel,
    navController: NavController,
    onWatchVideo: () -> Unit
) {
    when (item.type) {
        MediaType.TRACK -> {
            val isVid = item.aspectRatio > 1.2f
            if (isVid) {
                playAsVideo(item, viewModel, onWatchVideo)
            } else {
                viewModel.playTrack(item.toTrack(isVideo = false), isVideo = false)
            }
        }
        MediaType.ALBUM,
        MediaType.PLAYLIST -> navController.navigate("album/${item.id}")
        MediaType.ARTIST -> navController.navigate("artist/${item.id}")
        MediaType.UNKNOWN -> {
            viewModel.performSearch(item.title)
            navController.navigate("search")
        }
    }
}

private fun handleMediaItemLongClick(
    item: HomeMediaItem,
    onTrackLongPress: (Track) -> Unit,
    onAlbumLongPress: (Album) -> Unit,
    onPlaylistLongPress: (Playlist) -> Unit
) {
    when (item.type) {
        MediaType.TRACK -> onTrackLongPress(item.toTrack())
        MediaType.ALBUM -> onAlbumLongPress(
            Album(
                id = item.id,
                title = item.title,
                artist = item.subtitle.ifBlank { "Various Artists" },
                artUri = item.thumbnailUrl,
                tracks = emptyList()
            )
        )
        MediaType.PLAYLIST -> onPlaylistLongPress(
            Playlist(
                id = 0L,
                name = item.title,
                description = item.subtitle,
                coverArtUri = item.thumbnailUrl
            )
        )
        else -> {}
    }
}

private fun getFallbackMoodCategoryItems(): List<MoodCategoryItem> = listOf(
    MoodCategoryItem("Chill", "", stripeColor = 0xFF00B4D8L),
    MoodCategoryItem("Feel good", "", stripeColor = 0xFF2EC4B6L),
    MoodCategoryItem("Commute", "", stripeColor = 0xFFFFB703L),
    MoodCategoryItem("Focus", "", stripeColor = 0xFFE63946L),
    MoodCategoryItem("Energize", "", stripeColor = 0xFFFB8500L),
    MoodCategoryItem("Running", "", stripeColor = 0xFFE76F51L),
    MoodCategoryItem("Party", "", stripeColor = 0xFF7209B7L),
    MoodCategoryItem("Romance", "", stripeColor = 0xFFE05780L),
    MoodCategoryItem("Sleep", "", stripeColor = 0xFF3F51B5L)
)

private fun getDefaultRomanceItems(): List<HomeMediaItem> = listOf(
    HomeMediaItem(
        id = "VAdGW7QDJUI",
        title = "Chaleya",
        subtitle = "Arijit Singh, Shilpa Rao • Jawan",
        thumbnailUrl = "https://i.ytimg.com/vi/VAdGW7QDJUI/hqdefault.jpg",
        type = MediaType.TRACK
    ),
    HomeMediaItem(
        id = "IJq0cvO40Ass",
        title = "Tum Hi Ho",
        subtitle = "Arijit Singh • Aashiqui 2",
        thumbnailUrl = "https://i.ytimg.com/vi/IJq0cvO40Ass/hqdefault.jpg",
        type = MediaType.TRACK
    ),
    HomeMediaItem(
        id = "JFcgOboQZ08",
        title = "Kesariya",
        subtitle = "Arijit Singh, Pritam • Brahmāstra",
        thumbnailUrl = "https://i.ytimg.com/vi/JFcgOboQZ08/hqdefault.jpg",
        type = MediaType.TRACK
    ),
    HomeMediaItem(
        id = "ilNt2bikxDI",
        title = "Raataan Lambiyan",
        subtitle = "Jubin Nautiyal, Asees Kaur • Shershaah",
        thumbnailUrl = "https://i.ytimg.com/vi/ilNt2bikxDI/hqdefault.jpg",
        type = MediaType.TRACK
    ),
    HomeMediaItem(
        id = "mH_LFkW_oao",
        title = "Lover",
        subtitle = "Diljit Dosanjh • MoonChild Era",
        thumbnailUrl = "https://i.ytimg.com/vi/mH_LFkW_oao/hqdefault.jpg",
        type = MediaType.TRACK
    )
)

private fun getCuratedMoodItems(mood: String, shelfIndex: Int): List<HomeMediaItem> {
    return when (mood.lowercase()) {
        "relax" -> if (shelfIndex == 1) {
            listOf(
                HomeMediaItem("5qap5aO4i9A", "Lofi Hip Hop Radio", "Lofi Girl • Beats to Relax/Study", "https://i.ytimg.com/vi/5qap5aO4i9A/hqdefault.jpg", MediaType.TRACK),
                HomeMediaItem("DWcJFNfaw9c", "Weightless (Original)", "Marconi Union • Ambient Relax", "https://i.ytimg.com/vi/DWcJFNfaw9c/hqdefault.jpg", MediaType.TRACK),
                HomeMediaItem("jfKfPfyJRdk", "Relaxing Piano Music", "Peaceful Dream • Soft Melodies", "https://i.ytimg.com/vi/jfKfPfyJRdk/hqdefault.jpg", MediaType.TRACK)
            )
        } else {
            listOf(
                HomeMediaItem("ilNt2bikxDI", "Raataan Lambiyan", "Jubin Nautiyal, Asees Kaur", "https://i.ytimg.com/vi/ilNt2bikxDI/hqdefault.jpg", MediaType.TRACK),
                HomeMediaItem("VAdGW7QDJUI", "Chaleya (Acoustic)", "Arijit Singh, Shilpa Rao", "https://i.ytimg.com/vi/VAdGW7QDJUI/hqdefault.jpg", MediaType.TRACK),
                HomeMediaItem("WPni755-Krg", "Sunset Lover", "Petit Biscuit", "https://i.ytimg.com/vi/WPni755-Krg/hqdefault.jpg", MediaType.TRACK)
            )
        }
        "workout" -> if (shelfIndex == 1) {
            listOf(
                HomeMediaItem("YVkUvmDQ3HY", "Without Me", "Eminem", "https://i.ytimg.com/vi/YVkUvmDQ3HY/hqdefault.jpg", MediaType.TRACK, isExplicit = true),
                HomeMediaItem("34Na4j8AVgA", "Starboy", "The Weeknd ft. Daft Punk", "https://i.ytimg.com/vi/34Na4j8AVgA/hqdefault.jpg", MediaType.TRACK, isExplicit = true),
                HomeMediaItem("4NRXx6U8ABQ", "Blinding Lights", "The Weeknd", "https://i.ytimg.com/vi/4NRXx6U8ABQ/hqdefault.jpg", MediaType.TRACK)
            )
        } else {
            listOf(
                HomeMediaItem("e-ORhEE9VVg", "Blank Space", "Taylor Swift", "https://i.ytimg.com/vi/e-ORhEE9VVg/hqdefault.jpg", MediaType.TRACK),
                HomeMediaItem("hT_nvWreIhg", "Counting Stars", "OneRepublic", "https://i.ytimg.com/vi/hT_nvWreIhg/hqdefault.jpg", MediaType.TRACK),
                HomeMediaItem("ApXoWvfEYVU", "Sunflower", "Post Malone & Swae Lee", "https://i.ytimg.com/vi/ApXoWvfEYVU/hqdefault.jpg", MediaType.TRACK)
            )
        }
        "focus" -> listOf(
            HomeMediaItem("5qap5aO4i9A", "Deep Focus Beats", "Lofi Girl", "https://i.ytimg.com/vi/5qap5aO4i9A/hqdefault.jpg", MediaType.TRACK),
            HomeMediaItem("2OEL4P1Rz04", "Clair de Lune", "Claude Debussy • Classical", "https://i.ytimg.com/vi/2OEL4P1Rz04/hqdefault.jpg", MediaType.TRACK),
            HomeMediaItem("DWcJFNfaw9c", "Weightless (Original)", "Marconi Union", "https://i.ytimg.com/vi/DWcJFNfaw9c/hqdefault.jpg", MediaType.TRACK)
        )
        else -> listOf(
            HomeMediaItem("kPa7bsKwL-8", "Die With A Smile", "Lady Gaga & Bruno Mars", "https://i.ytimg.com/vi/kPa7bsKwL-8/hqdefault.jpg", MediaType.TRACK),
            HomeMediaItem("KRaWnd3LJfs", "Payphone", "Maroon 5 ft. Wiz Khalifa", "https://i.ytimg.com/vi/KRaWnd3LJfs/hqdefault.jpg", MediaType.TRACK, isExplicit = true),
            HomeMediaItem("yzTuBuRdAyA", "The Hills", "The Weeknd", "https://i.ytimg.com/vi/yzTuBuRdAyA/hqdefault.jpg", MediaType.TRACK, isExplicit = true)
        )
    }
}

@Composable
private fun CountryPickerModalSheet(
    selectedCountry: ChartCountry,
    onSelectCountry: (ChartCountry) -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = LocalEcoDotThemeTokens.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var searchQuery by remember { mutableStateOf("") }
    val filteredCountries = remember(searchQuery) {
        ChartCountryCatalog.filter(searchQuery)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = tokens.surfaceElevated,
        contentColor = tokens.textPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(540.dp)
                .padding(horizontal = 20.dp)
        ) {
            Text(
                text = "Charts & Home Feed Region",
                style = MaterialTheme.typography.titleLarge.copy(
                    fontSize = 19.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = tokens.textPrimary
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Select a country to update Top Artists, Video Charts & Home preferences (${ChartCountryCatalog.countries.size} available)",
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                color = tokens.textSecondary
            )
            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(tokens.surface)
                    .border(0.8.dp, tokens.borderSubtle, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = SimpIcons.Search,
                    contentDescription = null,
                    tint = tokens.textMuted,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (searchQuery.isEmpty()) {
                        Text(
                            text = "Search country or code (e.g. US, Japan, Brazil)...",
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp),
                            color = tokens.textMuted
                        )
                    }
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 13.5.sp,
                            color = tokens.textPrimary
                        ),
                        cursorBrush = SolidColor(tokens.accent),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (searchQuery.isNotEmpty()) {
                    Icon(
                        imageVector = SimpIcons.Close,
                        contentDescription = "Clear search",
                        tint = tokens.textSecondary,
                        modifier = Modifier
                            .size(18.dp)
                            .clickable { searchQuery = "" }
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = tokens.borderSubtle.copy(alpha = 0.6f))
            Spacer(modifier = Modifier.height(8.dp))

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                items(
                    items = filteredCountries,
                    key = { "${it.glCode}_${it.name}" }
                ) { country ->
                    val isSelected = country.glCode.equals(selectedCountry.glCode, ignoreCase = true)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (isSelected) tokens.accent.copy(alpha = 0.16f)
                                else tokens.surface.copy(alpha = 0.55f)
                            )
                            .border(
                                width = if (isSelected) 0.9.dp else 0.6.dp,
                                color = if (isSelected) tokens.accent.copy(alpha = 0.50f) else tokens.borderSubtle.copy(alpha = 0.5f),
                                shape = RoundedCornerShape(12.dp)
                            )
                            .clickable { onSelectCountry(country) }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(text = country.flagEmoji, fontSize = 18.sp)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = country.name,
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontSize = 14.5.sp,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                                ),
                                color = if (isSelected) tokens.accent else tokens.textPrimary
                            )
                            if (country.glCode != "ZZ") {
                                Text(
                                    text = "Region ${country.glCode} • Charts & Top Artists",
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
                                    color = tokens.textMuted
                                )
                            } else {
                                Text(
                                    text = "Worldwide music & video charts",
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
                                    color = tokens.textMuted
                                )
                            }
                        }
                        Surface(
                            color = if (isSelected) tokens.accent.copy(alpha = 0.22f) else tokens.surfaceElevated,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = if (country.glCode == "ZZ") "ALL" else country.glCode,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = if (isSelected) tokens.accent else tokens.textSecondary,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                            )
                        }
                        if (isSelected) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Icon(
                                imageVector = SimpIcons.Check,
                                contentDescription = "Selected",
                                tint = tokens.accent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DynamicFeedHeroBanner(
    context: com.example.ecodot.domain.model.DynamicFeedContext,
    onPlayMixClick: () -> Unit,
    onCountryClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalEcoDotThemeTokens.current
    val accent = remember(context.activeEvent?.accentHex, tokens.accent) {
        context.activeEvent?.accentHex?.let { Color(it) } ?: tokens.accent
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onPlayMixClick
            )
            .padding(top = 6.dp, bottom = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = context.heroEyebrow,
                fontFamily = InterFontFamily,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.2.sp,
                color = if (context.isFestivalActive) accent else tokens.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = "${context.flagEmoji} ${context.countryName} ▾",
                fontFamily = InterFontFamily,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                color = tokens.textSecondary,
                maxLines = 1,
                modifier = Modifier
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onCountryClick
                    )
                    .padding(vertical = 2.dp)
            )
        }

        Spacer(modifier = Modifier.height(4.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = context.heroTitle,
                fontFamily = poppinsFamily,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.4).sp,
                color = tokens.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = "Explore →",
                fontFamily = InterFontFamily,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (context.isFestivalActive) accent else tokens.accent
            )
        }

        Spacer(modifier = Modifier.height(2.dp))

        Text(
            text = context.heroSubtitle,
            fontFamily = InterFontFamily,
            fontSize = 12.5.sp,
            color = tokens.textSecondary.copy(alpha = 0.85f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.height(10.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(0.6.dp)
                .background(Color.White.copy(alpha = 0.08f))
        )
    }
}
