package com.example.ecodot.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker
import androidx.window.layout.WindowLayoutInfo
import kotlin.math.floor

enum class WindowWidthClass {
    COMPACT,
    MEDIUM,
    EXPANDED
}

enum class WindowHeightClass {
    COMPACT,
    MEDIUM,
    EXPANDED
}

enum class FoldPosture {
    FLAT,
    TABLETOP,
    BOOK
}

enum class PlayerLayoutMode {
    STACKED,
    SIDE_BY_SIDE,
    TOP_BOTTOM_HINGE
}

@Immutable
data class HingeBoundsDp(
    val leftDp: Float = 0f,
    val topDp: Float = 0f,
    val rightDp: Float = 0f,
    val bottomDp: Float = 0f
) {
    val widthDp: Float get() = (rightDp - leftDp).coerceAtLeast(0f)
    val heightDp: Float get() = (bottomDp - topDp).coerceAtLeast(0f)
}

@Immutable
data class EcoDotWindowInfo(
    val widthDp: Float = 411f,
    val heightDp: Float = 891f,
    val widthClass: WindowWidthClass = WindowWidthClass.COMPACT,
    val heightClass: WindowHeightClass = WindowHeightClass.MEDIUM,
    val isLandscape: Boolean = false,
    val isCompactWidth: Boolean = false,
    val isCompactHeight: Boolean = false,
    val isWideScreen: Boolean = false,
    val useNavigationRail: Boolean = false,
    val foldPosture: FoldPosture = FoldPosture.FLAT,
    val hingeBoundsDp: HingeBoundsDp? = null,
    val playerLayoutMode: PlayerLayoutMode = PlayerLayoutMode.STACKED
)

val LocalWindowInfo = compositionLocalOf { EcoDotWindowInfo() }
val LocalBottomContentPadding = compositionLocalOf { 136.dp }

/**
 * Pure, framework-free responsive geometry calculations for phones, rotated landscape,
 * Flip cover screens, Flex/Tabletop hinges, unfolded Folds, and Tablets.
 */
object AdaptiveMath {

    fun classifyWidth(widthDp: Float): WindowWidthClass = when {
        widthDp < 600f -> WindowWidthClass.COMPACT
        widthDp < 840f -> WindowWidthClass.MEDIUM
        else -> WindowWidthClass.EXPANDED
    }

    fun classifyHeight(heightDp: Float): WindowHeightClass = when {
        heightDp < 480f -> WindowHeightClass.COMPACT
        heightDp < 900f -> WindowHeightClass.MEDIUM
        else -> WindowHeightClass.EXPANDED
    }

    fun shouldUseNavigationRail(
        widthDp: Float,
        heightDp: Float,
        foldPosture: FoldPosture = FoldPosture.FLAT
    ): Boolean {
        if (widthDp >= 600f) return true
        // Rotated phones in landscape benefit hugely from a left rail freeing vertical space
        if (widthDp > heightDp && heightDp < 500f && widthDp >= 520f) return true
        return foldPosture == FoldPosture.BOOK && widthDp >= 520f
    }

    fun computePlayerLayoutMode(
        widthDp: Float,
        heightDp: Float,
        foldPosture: FoldPosture = FoldPosture.FLAT
    ): PlayerLayoutMode = when (foldPosture) {
        FoldPosture.TABLETOP -> PlayerLayoutMode.TOP_BOTTOM_HINGE
        FoldPosture.BOOK -> PlayerLayoutMode.SIDE_BY_SIDE
        FoldPosture.FLAT -> {
            val isLandscape = widthDp > heightDp
            if ((isLandscape && widthDp >= 520f) || widthDp >= 720f) {
                PlayerLayoutMode.SIDE_BY_SIDE
            } else {
                PlayerLayoutMode.STACKED
            }
        }
    }

    fun computeGridColumns(
        availableWidthDp: Float,
        minCardWidthDp: Float,
        minCols: Int = 2,
        maxCols: Int = 6
    ): Int {
        if (minCardWidthDp <= 0f) return minCols
        val raw = floor((availableWidthDp / minCardWidthDp).toDouble()).toInt()
        return raw.coerceIn(minCols, maxCols)
    }

    fun computeQuickPicksRows(heightDp: Float, isLandscape: Boolean): Int {
        return if (heightDp < 500f || isLandscape) 2 else 4
    }

    fun computeCompactShelfRows(heightDp: Float, isLandscape: Boolean): Int {
        return if (heightDp < 500f || isLandscape) 2 else 3
    }

    fun computeHorizontalGridColumnWidth(
        availableWidthDp: Float,
        maxItemWidthDp: Float = 360f
    ): Float {
        return (availableWidthDp - 44f).coerceIn(220f, maxItemWidthDp)
    }

    fun computeAdaptiveArtworkSizeDp(
        paneWidthDp: Float,
        paneHeightDp: Float,
        isTwoPane: Boolean
    ): Float {
        return if (isTwoPane) {
            minOf(paneWidthDp * 0.84f, paneHeightDp * 0.78f).coerceIn(140f, 380f)
        } else {
            minOf(paneWidthDp * 0.86f, paneHeightDp * 0.44f).coerceIn(150f, 400f)
        }
    }

    fun computeBottomContentPaddingDp(
        showNavChrome: Boolean,
        hasMiniPlayer: Boolean,
        useNavigationRail: Boolean
    ): Float = when {
        showNavChrome && !useNavigationRail -> if (hasMiniPlayer) 144f else 92f
        hasMiniPlayer -> 92f
        else -> 24f
    }
}

private tailrec fun Context.extractActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.extractActivity()
    else -> null
}

@Composable
fun rememberEcoDotWindowInfo(): EcoDotWindowInfo {
    val configuration = LocalConfiguration.current
    val context = LocalContext.current
    val density = LocalDensity.current
    val activity = remember(context) { context.extractActivity() }

    val layoutInfo by produceState<WindowLayoutInfo?>(initialValue = null, key1 = activity) {
        if (activity == null) return@produceState
        runCatching {
            WindowInfoTracker.getOrCreate(activity)
                .windowLayoutInfo(activity)
                .collect { value = it }
        }
    }

    val widthDp = configuration.screenWidthDp.toFloat().coerceAtLeast(240f)
    val heightDp = configuration.screenHeightDp.toFloat().coerceAtLeast(240f)
    val isLandscape = widthDp > heightDp

    val foldingFeature = remember(layoutInfo) {
        layoutInfo?.displayFeatures?.filterIsInstance<FoldingFeature>()?.firstOrNull()
    }

    val foldPosture = when {
        foldingFeature == null -> FoldPosture.FLAT
        foldingFeature.state == FoldingFeature.State.HALF_OPENED &&
            foldingFeature.orientation == FoldingFeature.Orientation.HORIZONTAL -> FoldPosture.TABLETOP
        foldingFeature.state == FoldingFeature.State.HALF_OPENED &&
            foldingFeature.orientation == FoldingFeature.Orientation.VERTICAL -> FoldPosture.BOOK
        else -> FoldPosture.FLAT
    }

    val hingeBoundsDp = remember(foldingFeature, density) {
        foldingFeature?.bounds?.takeIf { !it.isEmpty }?.let { rect ->
            with(density) {
                HingeBoundsDp(
                    leftDp = rect.left.toDp().value,
                    topDp = rect.top.toDp().value,
                    rightDp = rect.right.toDp().value,
                    bottomDp = rect.bottom.toDp().value
                )
            }
        }
    }

    val widthClass = AdaptiveMath.classifyWidth(widthDp)
    val heightClass = AdaptiveMath.classifyHeight(heightDp)
    val useRail = AdaptiveMath.shouldUseNavigationRail(widthDp, heightDp, foldPosture)
    val playerMode = AdaptiveMath.computePlayerLayoutMode(widthDp, heightDp, foldPosture)

    return remember(
        widthDp,
        heightDp,
        widthClass,
        heightClass,
        isLandscape,
        useRail,
        foldPosture,
        hingeBoundsDp,
        playerMode
    ) {
        EcoDotWindowInfo(
            widthDp = widthDp,
            heightDp = heightDp,
            widthClass = widthClass,
            heightClass = heightClass,
            isLandscape = isLandscape,
            isCompactWidth = widthDp < 360f,
            isCompactHeight = heightDp < 500f,
            isWideScreen = widthDp >= 600f,
            useNavigationRail = useRail,
            foldPosture = foldPosture,
            hingeBoundsDp = hingeBoundsDp,
            playerLayoutMode = playerMode
        )
    }
}

@Composable
fun AdaptiveCenteredBox(
    modifier: Modifier = Modifier,
    maxWidth: Dp = 840.dp,
    contentAlignment: Alignment = Alignment.TopCenter,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = contentAlignment
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = maxWidth),
            content = content
        )
    }
}
