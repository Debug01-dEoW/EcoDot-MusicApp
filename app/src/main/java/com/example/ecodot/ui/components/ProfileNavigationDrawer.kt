package com.example.ecodot.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import coil.request.ImageRequest
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import com.example.ecodot.data.local.entities.UserProfile
import com.example.ecodot.ui.theme.Campaign
import com.example.ecodot.ui.theme.History
import com.example.ecodot.ui.theme.InterFontFamily
import com.example.ecodot.ui.theme.LocalEcoDotThemeTokens
import com.example.ecodot.ui.theme.Notifications
import com.example.ecodot.ui.theme.Person
import com.example.ecodot.ui.theme.Settings
import com.example.ecodot.ui.theme.SimpIcons
import com.example.ecodot.ui.theme.TrendingUp
import com.example.ecodot.ui.theme.poppinsFamily

/**
 * Left-sliding Spotify-style profile navigation drawer providing direct access to
 * Profile, Listening Stats, Recents, Notifications, Updates, and Settings.
 * Scales cleanly across phones, flip cover screens, foldables, and tablets.
 */
@Composable
fun ProfileNavigationDrawerOverlay(
    visible: Boolean,
    userProfile: UserProfile?,
    username: String,
    isGuest: Boolean,
    unreadNotificationsCount: Int,
    hasUpdateAvailable: Boolean,
    versionLabel: String,
    onDismiss: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenStats: () -> Unit,
    onOpenRecents: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenUpdates: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalEcoDotThemeTokens.current
    val displayName = when {
        isGuest -> "Guest Listener"
        username.isNotBlank() -> "@${username.removePrefix("@")}"
        else -> "EcoDot Listener"
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .zIndex(900f)
    ) {
        val drawerWidth = minOf(maxWidth * 0.84f, 326.dp).coerceAtLeast(240.dp)
        val drawerWidthPx = with(LocalDensity.current) { drawerWidth.toPx() }
        val dragOffsetPx = remember { Animatable(0f) }
        val scope = rememberCoroutineScope()

        LaunchedEffect(visible) {
            if (visible) dragOffsetPx.snapTo(0f)
        }

        val openFraction = (1f + (dragOffsetPx.value / drawerWidthPx.coerceAtLeast(1f))).coerceIn(0f, 1f)
        val swipeToCloseModifier = Modifier.pointerInput(drawerWidthPx, visible) {
            if (!visible) return@pointerInput
            val velocityTracker = VelocityTracker()
            detectHorizontalDragGestures(
                onDragStart = { velocityTracker.resetTracking() },
                onHorizontalDrag = { change, dragAmount ->
                    velocityTracker.addPosition(change.uptimeMillis, change.position)
                    val target = (dragOffsetPx.value + dragAmount).coerceIn(-drawerWidthPx, 0f)
                    if (dragAmount < 0f || dragOffsetPx.value < 0f) {
                        change.consume()
                        scope.launch { dragOffsetPx.snapTo(target) }
                    }
                },
                onDragEnd = {
                    val velocityX = velocityTracker.calculateVelocity().x
                    val shouldDismiss = dragOffsetPx.value < -drawerWidthPx * 0.28f || velocityX < -600f
                    scope.launch {
                        if (shouldDismiss) {
                            dragOffsetPx.animateTo(
                                targetValue = -drawerWidthPx,
                                animationSpec = tween(180, easing = FastOutSlowInEasing)
                            )
                            onDismiss()
                        } else {
                            dragOffsetPx.animateTo(
                                targetValue = 0f,
                                animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMedium)
                            )
                        }
                    }
                },
                onDragCancel = {
                    scope.launch {
                        dragOffsetPx.animateTo(
                            targetValue = 0f,
                            animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMedium)
                        )
                    }
                }
            )
        }

        // Dimmed backdrop scrim (fades proportionally as the user swipes the drawer shut)
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(200)),
            exit = fadeOut(tween(180))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.62f * openFraction))
                    .then(swipeToCloseModifier)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss
                    )
            )
        }

        // Slide-in left panel with live swipe-left-to-dismiss gesture
        AnimatedVisibility(
            visible = visible,
            enter = slideInHorizontally(
                initialOffsetX = { -it },
                animationSpec = tween(260, easing = FastOutSlowInEasing)
            ) + fadeIn(tween(180)),
            exit = slideOutHorizontally(
                targetOffsetX = { -it },
                animationSpec = tween(220, easing = FastOutSlowInEasing)
            ) + fadeOut(tween(150)),
            modifier = Modifier.align(Alignment.CenterStart)
        ) {
            Column(
                modifier = Modifier
                    .width(drawerWidth)
                    .fillMaxHeight()
                    .offset { IntOffset(dragOffsetPx.value.roundToInt(), 0) }
                    .background(tokens.surfaceElevated)
                    .then(swipeToCloseModifier)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .displayCutoutPadding()
                    .verticalScroll(rememberScrollState())
            ) {
                // Header: Avatar + username + View profile
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            onDismiss()
                            onOpenProfile()
                        }
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .clip(CircleShape)
                            .background(tokens.surfaceHighest)
                            .border(1.dp, tokens.borderSubtle, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        if (!userProfile?.avatarUri.isNullOrEmpty()) {
                            AsyncImage(
                                model = ImageRequest.Builder(LocalContext.current)
                                    .data(userProfile?.avatarUri)
                                    .size(200, 200)
                                    .crossfade(true)
                                    .build(),
                                contentDescription = "Profile photo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(
                                imageVector = SimpIcons.Person,
                                contentDescription = null,
                                tint = tokens.accent,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = displayName,
                            color = tokens.textPrimary,
                            fontFamily = poppinsFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "View profile",
                            color = tokens.textSecondary,
                            fontFamily = InterFontFamily,
                            fontSize = 13.sp,
                            maxLines = 1
                        )
                    }
                }

                HorizontalDivider(
                    color = tokens.borderSubtle,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )

                Spacer(modifier = Modifier.height(10.dp))

                DrawerMenuItem(
                    icon = SimpIcons.Person,
                    label = "Profile",
                    onClick = {
                        onDismiss()
                        onOpenProfile()
                    }
                )
                DrawerMenuItem(
                    icon = SimpIcons.TrendingUp,
                    label = "Listening stats",
                    onClick = {
                        onDismiss()
                        onOpenStats()
                    }
                )
                DrawerMenuItem(
                    icon = SimpIcons.History,
                    label = "Recents",
                    onClick = {
                        onDismiss()
                        onOpenRecents()
                    }
                )
                DrawerMenuItem(
                    icon = SimpIcons.Notifications,
                    label = "Notifications",
                    badgeCount = unreadNotificationsCount,
                    onClick = {
                        onDismiss()
                        onOpenNotifications()
                    }
                )
                DrawerMenuItem(
                    icon = SimpIcons.Campaign,
                    label = "Your Updates",
                    showDot = hasUpdateAvailable,
                    onClick = {
                        onDismiss()
                        onOpenUpdates()
                    }
                )
                DrawerMenuItem(
                    icon = SimpIcons.Settings,
                    label = "Settings and privacy",
                    onClick = {
                        onDismiss()
                        onOpenSettings()
                    }
                )

                Spacer(modifier = Modifier.weight(1f, fill = true))

                HorizontalDivider(
                    color = tokens.borderSubtle,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                )
                Text(
                    text = "EcoDot $versionLabel",
                    color = tokens.textMuted,
                    fontFamily = InterFontFamily,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 22.dp, vertical = 8.dp)
                )
            }
        }
    }
}

@Composable
private fun DrawerMenuItem(
    icon: ImageVector,
    label: String,
    badgeCount: Int = 0,
    showDot: Boolean = false,
    onClick: () -> Unit
) {
    val tokens = LocalEcoDotThemeTokens.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tokens.textPrimary,
            modifier = Modifier.size(23.dp)
        )
        Text(
            text = label,
            color = tokens.textPrimary,
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 16.sp,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        when {
            badgeCount > 0 -> {
                Surface(shape = CircleShape, color = tokens.accent) {
                    Text(
                        text = badgeCount.coerceAtMost(99).toString(),
                        color = tokens.onAccent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }
            showDot -> {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(tokens.accent)
                )
            }
        }
    }
}
