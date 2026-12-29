package com.example.ecodot.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.ecodot.notifications.AppNotificationEntry
import com.example.ecodot.notifications.AppNotificationType
import com.example.ecodot.notifications.NotificationInboxStore
import com.example.ecodot.ui.components.AdaptiveCenteredBox
import com.example.ecodot.ui.components.LocalBottomContentPadding
import com.example.ecodot.ui.theme.ArrowBackIos
import com.example.ecodot.ui.theme.AutoAwesome
import com.example.ecodot.ui.theme.Check
import com.example.ecodot.ui.theme.Close
import com.example.ecodot.ui.theme.DeleteOutline
import com.example.ecodot.ui.theme.EcoDotAmbientBackdrop
import com.example.ecodot.ui.theme.Favorite
import com.example.ecodot.ui.theme.Groups
import com.example.ecodot.ui.theme.InterFontFamily
import com.example.ecodot.ui.theme.LocalEcoDotThemeTokens
import com.example.ecodot.ui.theme.Notifications
import com.example.ecodot.ui.theme.Person
import com.example.ecodot.ui.theme.SimpIcons
import com.example.ecodot.ui.theme.SystemUpdate
import com.example.ecodot.ui.theme.poppinsFamily
import com.example.ecodot.ui.viewmodel.MusicViewModel
import com.google.firebase.auth.FirebaseAuth

/**
 * In-app Notifications Center displaying:
 * 1. Incoming Friend Requests with Accept / Decline actions
 * 2. Live Jam Invites with one-tap Join
 * 3. Every notification pushed by EcoDot (updates, backups, daily discovery, support & friend online vibe alerts)
 */
@Composable
fun NotificationsScreen(
    viewModel: MusicViewModel,
    navController: NavController,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val tokens = LocalEcoDotThemeTokens.current
    val bottomPad = LocalBottomContentPadding.current

    val authSession by viewModel.authSessionState.collectAsState()
    val friendships by viewModel.friendships.collectAsState()
    val jamInvites by viewModel.incomingJamInvites.collectAsState()
    val inboxEntries by NotificationInboxStore.entries.collectAsState()

    val myUid = remember(authSession.mode, authSession.email) {
        runCatching { FirebaseAuth.getInstance().currentUser?.uid.orEmpty() }.getOrDefault("")
    }

    LaunchedEffect(authSession.mode) {
        NotificationInboxStore.ensureLoaded(context)
        if (authSession.mode.isGoogleAccount) {
            viewModel.refreshFriendsAndJams()
            viewModel.checkFriendsOnlinePresenceAndNotify()
        }
    }

    var joiningCode by remember { mutableStateOf<String?>(null) }

    val incomingRequests = remember(friendships, myUid) {
        friendships.filter { it.isIncomingFor(myUid) }
    }
    val hasUnread = remember(inboxEntries) { inboxEntries.any { !it.isRead } }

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
        AdaptiveCenteredBox(
            maxWidth = 720.dp,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .displayCutoutPadding()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { navController.popBackStack() }) {
                            Icon(
                                imageVector = SimpIcons.ArrowBackIos,
                                contentDescription = "Back",
                                tint = tokens.textPrimary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        Text(
                            text = "Notifications",
                            fontFamily = poppinsFamily,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = tokens.textPrimary
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (hasUnread) {
                            TextButton(onClick = { NotificationInboxStore.markAllRead(context) }) {
                                Text(
                                    text = "Mark read",
                                    fontFamily = InterFontFamily,
                                    fontSize = 12.sp,
                                    color = tokens.accent,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        if (inboxEntries.isNotEmpty()) {
                            IconButton(onClick = {
                                NotificationInboxStore.clearAll(context)
                                Toast.makeText(context, "Notifications cleared", Toast.LENGTH_SHORT).show()
                            }) {
                                Icon(
                                    imageVector = SimpIcons.DeleteOutline,
                                    contentDescription = "Clear all",
                                    tint = tokens.textSecondary,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                    }
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 20.dp,
                        end = 20.dp,
                        top = 10.dp,
                        bottom = bottomPad + 24.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // 1. Incoming Friend Requests
                    if (incomingRequests.isNotEmpty()) {
                        item {
                            Text(
                                text = "FRIEND REQUESTS (${incomingRequests.size})",
                                fontFamily = InterFontFamily,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.3.sp,
                                color = tokens.textMuted,
                                modifier = Modifier.padding(start = 4.dp)
                            )
                        }
                        items(incomingRequests, key = { "n_freq_${it.pairId}" }) { rec ->
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = tokens.surfaceElevated,
                                border = BorderStroke(0.8.dp, tokens.accent.copy(alpha = 0.4f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(42.dp)
                                                .clip(CircleShape)
                                                .background(tokens.surfaceHighest),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (!rec.senderAvatarUrl.isNullOrBlank()) {
                                                AsyncImage(
                                                    model = ImageRequest.Builder(context).data(rec.senderAvatarUrl).size(128, 128).crossfade(true).build(),
                                                    contentDescription = null,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            } else {
                                                Icon(SimpIcons.Person, contentDescription = null, tint = tokens.accent, modifier = Modifier.size(20.dp))
                                            }
                                        }
                                        Column {
                                            Text(
                                                text = "@${rec.senderUsername}",
                                                fontFamily = poppinsFamily,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = tokens.textPrimary
                                            )
                                            Text(
                                                text = "Sent you a friend request",
                                                fontFamily = InterFontFamily,
                                                fontSize = 11.5.sp,
                                                color = tokens.textSecondary
                                            )
                                        }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        IconButton(
                                            onClick = {
                                                viewModel.respondToFriendRequest(rec.pairId, accept = false) { msg ->
                                                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                                }
                                            },
                                            modifier = Modifier
                                                .size(36.dp)
                                                .clip(CircleShape)
                                                .background(tokens.surface)
                                        ) {
                                            Icon(SimpIcons.Close, contentDescription = "Decline", tint = tokens.textSecondary, modifier = Modifier.size(18.dp))
                                        }
                                        IconButton(
                                            onClick = {
                                                viewModel.respondToFriendRequest(rec.pairId, accept = true) { msg ->
                                                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                                }
                                            },
                                            modifier = Modifier
                                                .size(36.dp)
                                                .clip(CircleShape)
                                                .background(tokens.accent)
                                        ) {
                                            Icon(SimpIcons.Check, contentDescription = "Accept", tint = tokens.onAccent, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 2. Live Jam Invites
                    if (jamInvites.isNotEmpty()) {
                        item {
                            Text(
                                text = "JAM INVITES (${jamInvites.size})",
                                fontFamily = InterFontFamily,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.3.sp,
                                color = tokens.textMuted,
                                modifier = Modifier.padding(start = 4.dp, top = 4.dp)
                            )
                        }
                        items(jamInvites, key = { "n_jam_${it.code}" }) { invite ->
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = tokens.surfaceElevated,
                                border = BorderStroke(0.75.dp, tokens.accent.copy(alpha = 0.35f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                        Text(
                                            text = "@${invite.hostUsername} invited you to Jam",
                                            fontFamily = poppinsFamily,
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = tokens.textPrimary
                                        )
                                        Text(
                                            text = invite.currentTrackTitle.ifBlank { "Room ${invite.code}" },
                                            fontFamily = InterFontFamily,
                                            fontSize = 11.5.sp,
                                            color = tokens.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Button(
                                        enabled = joiningCode == null,
                                        onClick = {
                                            joiningCode = invite.code
                                            viewModel.joinJamByCode(invite.code) { res ->
                                                joiningCode = null
                                                val msg = res.fold(
                                                    onSuccess = {
                                                        navController.navigate("friends_jam")
                                                        "Joined Jam ${it.code}!"
                                                    },
                                                    onFailure = { it.localizedMessage ?: "Could not join Jam." }
                                                )
                                                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                            }
                                        },
                                        shape = CircleShape,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = tokens.accent,
                                            contentColor = tokens.onAccent
                                        )
                                    ) {
                                        Text(
                                            text = if (joiningCode == invite.code) "Joining..." else "Join",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 3. All App Notifications History
                    item {
                        Text(
                            text = "RECENT ACTIVITY",
                            fontFamily = InterFontFamily,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.3.sp,
                            color = tokens.textMuted,
                            modifier = Modifier.padding(start = 4.dp, top = 4.dp)
                        )
                    }

                    if (inboxEntries.isEmpty() && incomingRequests.isEmpty() && jamInvites.isEmpty()) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = tokens.surfaceElevated,
                                border = BorderStroke(0.65.dp, tokens.borderSubtle),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = SimpIcons.Notifications,
                                        contentDescription = null,
                                        tint = tokens.textMuted,
                                        modifier = Modifier.size(30.dp)
                                    )
                                    Text(
                                        text = "All caught up",
                                        fontFamily = poppinsFamily,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = tokens.textPrimary
                                    )
                                    Text(
                                        text = "App updates, auto-backups, daily picks, friend requests, and friend vibe reminders will appear here.",
                                        fontFamily = InterFontFamily,
                                        fontSize = 12.sp,
                                        color = tokens.textSecondary
                                    )
                                }
                            }
                        }
                    } else {
                        items(inboxEntries, key = { it.id }) { entry ->
                            NotificationHistoryCard(
                                entry = entry,
                                onClick = {
                                    NotificationInboxStore.markRead(context, entry.id)
                                    when (entry.route) {
                                        "friends_jam" -> navController.navigate("friends_jam")
                                        "settings" -> navController.navigate("settings")
                                        "profile" -> navController.navigate("profile")
                                        "notifications" -> Unit
                                        else -> Unit
                                    }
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
private fun NotificationHistoryCard(
    entry: AppNotificationEntry,
    onClick: () -> Unit
) {
    val tokens = LocalEcoDotThemeTokens.current
    val icon = when (entry.type) {
        AppNotificationType.UPDATE -> SimpIcons.SystemUpdate
        AppNotificationType.AUTO_BACKUP -> SimpIcons.Check
        AppNotificationType.SUPPORT -> SimpIcons.Favorite
        AppNotificationType.FRIEND_REQUEST,
        AppNotificationType.FRIEND_ONLINE,
        AppNotificationType.JAM_INVITE -> SimpIcons.Groups
        AppNotificationType.DAILY_DISCOVERY -> SimpIcons.AutoAwesome
    }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (!entry.isRead) tokens.surfaceElevated else tokens.surface,
        border = BorderStroke(
            0.7.dp,
            if (!entry.isRead) tokens.accent.copy(alpha = 0.35f) else tokens.borderSubtle
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(tokens.accent.copy(alpha = if (!entry.isRead) 0.18f else 0.10f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = tokens.accent, modifier = Modifier.size(18.dp))
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = entry.title,
                        fontFamily = poppinsFamily,
                        fontSize = 13.5.sp,
                        fontWeight = if (!entry.isRead) FontWeight.SemiBold else FontWeight.Medium,
                        color = tokens.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = formatRelativeTime(entry.timestampMs),
                        fontFamily = InterFontFamily,
                        fontSize = 10.5.sp,
                        color = tokens.textMuted
                    )
                }
                Text(
                    text = entry.body,
                    fontFamily = InterFontFamily,
                    fontSize = 12.sp,
                    color = tokens.textSecondary,
                    lineHeight = 16.sp
                )
            }
            if (!entry.isRead) {
                Box(
                    modifier = Modifier
                        .padding(top = 6.dp)
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(tokens.accent)
                )
            }
        }
    }
}

private fun formatRelativeTime(tsMs: Long): String {
    if (tsMs <= 0L) return ""
    val diffMs = (System.currentTimeMillis() - tsMs).coerceAtLeast(0L)
    val mins = diffMs / 60_000L
    return when {
        mins < 1L -> "Just now"
        mins < 60L -> "${mins}m ago"
        mins < 1_440L -> "${mins / 60L}h ago"
        else -> "${mins / 1_440L}d ago"
    }
}
