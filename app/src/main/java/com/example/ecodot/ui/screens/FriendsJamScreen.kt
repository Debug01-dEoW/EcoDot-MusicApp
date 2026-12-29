package com.example.ecodot.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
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
import com.example.ecodot.data.local.entities.Track
import com.example.ecodot.domain.model.AuthMode
import com.example.ecodot.domain.model.FriendshipRecord
import com.example.ecodot.domain.model.FriendshipStatus
import com.example.ecodot.domain.model.JamConnectionMode
import com.example.ecodot.domain.model.JamQueueItem
import com.example.ecodot.domain.model.JamSessionState
import com.example.ecodot.domain.model.PublicUserProfile
import com.example.ecodot.ui.components.AdaptiveCenteredBox
import com.example.ecodot.ui.components.LocalBottomContentPadding
import com.example.ecodot.ui.theme.Add
import com.example.ecodot.ui.theme.ArrowBackIos
import com.example.ecodot.ui.theme.Check
import com.example.ecodot.ui.theme.Close
import com.example.ecodot.ui.theme.Delete
import com.example.ecodot.ui.theme.EcoDotAmbientBackdrop
import com.example.ecodot.ui.theme.Groups
import com.example.ecodot.ui.theme.InterFontFamily
import com.example.ecodot.ui.theme.LocalEcoDotThemeTokens
import com.example.ecodot.ui.theme.MusicNote
import com.example.ecodot.ui.theme.Person
import com.example.ecodot.ui.theme.Refresh
import com.example.ecodot.ui.theme.Search
import com.example.ecodot.ui.theme.Share
import com.example.ecodot.ui.theme.SimpIcons
import com.example.ecodot.ui.theme.poppinsFamily
import com.example.ecodot.ui.viewmodel.MusicViewModel
import com.google.firebase.auth.FirebaseAuth

/**
 * Global Friends, Username Search, Friend Requests & Secure Listen Together / Jam screen.
 * Reached from Home '+' menu and Library's Invite Friends / Jam button.
 * Only exposes @username + optional avatar URL — never real name, email, city, or pincode.
 */
@Composable
fun FriendsJamScreen(
    viewModel: MusicViewModel,
    navController: NavController,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val tokens = LocalEcoDotThemeTokens.current
    val bottomPad = LocalBottomContentPadding.current

    val authSession by viewModel.authSessionState.collectAsState()
    val friendships by viewModel.friendships.collectAsState()
    val searchResults by viewModel.userSearchResults.collectAsState()
    val isSearching by viewModel.isSearchingUsers.collectAsState()
    val activeJam by viewModel.activeJamSession.collectAsState()
    val jamInvites by viewModel.incomingJamInvites.collectAsState()
    val jamQueue by viewModel.jamQueue.collectAsState()
    val jamOnlineUids by viewModel.jamOnlineUids.collectAsState()
    val jamConnectionMode by viewModel.jamConnectionMode.collectAsState()
    val currentTrack by viewModel.currentTrack.collectAsState()
    val isSocialBusy by viewModel.isSocialLoading.collectAsState()
    val myUid = remember(authSession.mode, authSession.email) {
        runCatching { FirebaseAuth.getInstance().currentUser?.uid.orEmpty() }.getOrDefault("")
    }

    var searchQuery by remember { mutableStateOf("") }
    var joinCode by remember { mutableStateOf("") }
    var joiningCode by remember { mutableStateOf<String?>(null) }
    var isCheckingVerification by remember { mutableStateOf(false) }
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Friends & Invites, 1 = Jam
    var showAddSongSheet by remember { mutableStateOf(false) }
    var kickTarget by remember { mutableStateOf<Pair<String, String>?>(null) }
    var transferTarget by remember { mutableStateOf<Pair<String, String>?>(null) }
    val isVerifiedAccount = authSession.mode.hasCloudSync

    LaunchedEffect(authSession.mode) {
        if (authSession.mode.isGoogleAccount) {
            viewModel.refreshFriendsAndJams()
        }
        if (authSession.mode == AuthMode.GOOGLE_PENDING_SYNC) {
            viewModel.refreshEmailVerificationStatus {}
        }
    }

    val incomingRequests = remember(friendships, myUid) {
        friendships.filter { it.isIncomingFor(myUid) }
    }
    val outgoingRequests = remember(friendships, myUid) {
        friendships.filter { it.isOutgoingFor(myUid) }
    }
    val acceptedFriends = remember(friendships) {
        friendships.filter { it.status == FriendshipStatus.ACCEPTED }
    }
    val existingFriendUids = remember(friendships, myUid) {
        friendships.map { it.friendUid(myUid) }.toSet()
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = tokens.accent,
        unfocusedBorderColor = tokens.borderSubtle,
        focusedTextColor = tokens.textPrimary,
        unfocusedTextColor = tokens.textPrimary,
        focusedLabelColor = tokens.accent,
        unfocusedLabelColor = tokens.textSecondary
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
        AdaptiveCenteredBox(
            maxWidth = 720.dp,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .displayCutoutPadding()
                .imePadding()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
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
                            text = "Friends & Jam",
                            fontFamily = poppinsFamily,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = tokens.textPrimary
                        )
                    }
                    if (authSession.mode.isGoogleAccount) {
                        IconButton(
                            enabled = !isSocialBusy,
                            onClick = { viewModel.refreshFriendsAndJams() }
                        ) {
                            Icon(
                                imageVector = SimpIcons.Refresh,
                                contentDescription = "Refresh",
                                tint = tokens.textPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                if (!authSession.mode.isGoogleAccount) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = tokens.surfaceElevated,
                            border = BorderStroke(0.75.dp, tokens.borderSubtle),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(56.dp)
                                        .clip(CircleShape)
                                        .background(tokens.accent.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = SimpIcons.Groups,
                                        contentDescription = null,
                                        tint = tokens.accent,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                                Text(
                                    text = "Listen globally with friends",
                                    fontFamily = poppinsFamily,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = tokens.textPrimary
                                )
                                Text(
                                    text = "Sign in with a verified Google or email account to invite friends, send requests, and host secure Jam sessions from anywhere.",
                                    fontFamily = InterFontFamily,
                                    fontSize = 12.5.sp,
                                    color = tokens.textSecondary
                                )
                                Button(
                                    onClick = { viewModel.openAuthGate() },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = tokens.accent,
                                        contentColor = tokens.onAccent
                                    ),
                                    shape = CircleShape
                                ) {
                                    Text("Sign in", fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                    return@Column
                }

                // Segmented Switch
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 6.dp)
                        .clip(CircleShape)
                        .background(tokens.surfaceElevated)
                        .padding(4.dp)
                ) {
                    val inviteBadge = if (incomingRequests.isNotEmpty()) " (${incomingRequests.size})" else ""
                    SocialTabPill(
                        label = "Friends$inviteBadge",
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        modifier = Modifier.weight(1f)
                    )
                    val jamBadge = if (activeJam != null) " • Live" else if (jamInvites.isNotEmpty()) " (${jamInvites.size})" else ""
                    SocialTabPill(
                        label = "Jam$jamBadge",
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        modifier = Modifier.weight(1f)
                    )
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 20.dp,
                        end = 20.dp,
                        top = 12.dp,
                        bottom = bottomPad + 24.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (!isVerifiedAccount) {
                        item {
                            VerifyEmailSocialBanner(
                                isChecking = isCheckingVerification,
                                onResend = {
                                    viewModel.resendVerificationEmail { res ->
                                        val msg = res.fold(
                                            onSuccess = { it },
                                            onFailure = { it.localizedMessage ?: "Couldn't send verification email." }
                                        )
                                        Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                    }
                                },
                                onRefresh = {
                                    isCheckingVerification = true
                                    viewModel.refreshEmailVerificationStatus { res ->
                                        isCheckingVerification = false
                                        val msg = res.fold(
                                            onSuccess = { verified ->
                                                if (verified) "Account verified! You can now invite friends and start Jams."
                                                else "Still waiting for email verification. Check your inbox and spam folder."
                                            },
                                            onFailure = { it.localizedMessage ?: "Couldn't check verification status." }
                                        )
                                        Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                    }
                                }
                            )
                        }
                    }
                    if (selectedTab == 0) {
                        // Search by @username
                        item {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = tokens.surfaceElevated,
                                border = BorderStroke(0.7.dp, tokens.borderSubtle),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = "FIND FRIENDS BY USERNAME",
                                        fontFamily = InterFontFamily,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 1.2.sp,
                                        color = tokens.textMuted
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedTextField(
                                            value = searchQuery,
                                            onValueChange = {
                                                searchQuery = com.example.ecodot.domain.model.AuthValidation.filterUsernameInput(it)
                                                if (searchQuery.length >= 2) {
                                                    viewModel.searchUsersByUsername(searchQuery)
                                                }
                                            },
                                            placeholder = { Text("Search @username...") },
                                            leadingIcon = {
                                                Icon(SimpIcons.Search, contentDescription = null, tint = tokens.textMuted)
                                            },
                                            singleLine = true,
                                            shape = RoundedCornerShape(14.dp),
                                            colors = fieldColors,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Button(
                                            onClick = { viewModel.searchUsersByUsername(searchQuery) },
                                            enabled = searchQuery.removePrefix("@").length >= 2 && !isSearching,
                                            shape = RoundedCornerShape(14.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = tokens.accent,
                                                contentColor = tokens.onAccent
                                            ),
                                            modifier = Modifier.height(52.dp)
                                        ) {
                                            Text(if (isSearching) "..." else "Find", fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                    Text(
                                        text = "Your public handle: ${authSession.displayHandle} · Real name & address are never shared.",
                                        fontFamily = InterFontFamily,
                                        fontSize = 11.sp,
                                        color = tokens.textMuted
                                    )
                                }
                            }
                        }

                        if (searchQuery.removePrefix("@").length >= 2 && searchResults.isNotEmpty()) {
                            item { SectionEyebrow("SEARCH RESULTS") }
                            items(searchResults, key = { "res_${it.uid}" }) { user ->
                                val alreadyConnected = user.uid in existingFriendUids
                                UserSearchResultCard(
                                    profile = user,
                                    alreadyConnected = alreadyConnected,
                                    canInvite = isVerifiedAccount,
                                    onInvite = {
                                        viewModel.sendFriendRequest(user) { res ->
                                            val msg = res.fold(
                                                onSuccess = { "Invite sent to @${user.username}" },
                                                onFailure = { it.localizedMessage ?: "Couldn't send invite." }
                                            )
                                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                )
                            }
                        } else if (searchQuery.removePrefix("@").length >= 2 && !isSearching) {
                            item {
                                Text(
                                    text = "No matching @username found yet.",
                                    fontFamily = InterFontFamily,
                                    fontSize = 12.5.sp,
                                    color = tokens.textSecondary,
                                    modifier = Modifier.padding(horizontal = 4.dp)
                                )
                            }
                        }

                        if (incomingRequests.isNotEmpty()) {
                            item { SectionEyebrow("FRIEND REQUESTS (${incomingRequests.size})") }
                            items(incomingRequests, key = { "in_${it.pairId}" }) { rec ->
                                IncomingRequestCard(
                                    record = rec,
                                    onAccept = {
                                        viewModel.respondToFriendRequest(rec.pairId, accept = true) { msg ->
                                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    onDecline = {
                                        viewModel.respondToFriendRequest(rec.pairId, accept = false) { msg ->
                                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                )
                            }
                        }

                        item { SectionEyebrow("FRIENDS (${acceptedFriends.size})") }
                        if (acceptedFriends.isEmpty()) {
                            item {
                                EmptyHintCard(
                                    title = "No friends yet",
                                    subtitle = "Search a friend's @username above to send an invite, then start a global Jam session together."
                                )
                            }
                        } else {
                            items(acceptedFriends, key = { "fr_${it.pairId}" }) { rec ->
                                FriendRowCard(
                                    record = rec,
                                    myUid = myUid,
                                    hasActiveJam = activeJam != null,
                                    canInviteOrHost = isVerifiedAccount,
                                    onJamAction = {
                                        val friendUid = rec.friendUid(myUid)
                                        val jam = activeJam
                                        if (jam != null) {
                                            viewModel.inviteFriendToActiveJam(friendUid) { msg ->
                                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                            }
                                        } else {
                                            viewModel.startJamSession(inviteFriendUid = friendUid) { res ->
                                                val msg = res.fold(
                                                    onSuccess = {
                                                        selectedTab = 1
                                                        "Jam ${it.code} started & invite sent!"
                                                    },
                                                    onFailure = { it.localizedMessage ?: "Couldn't start Jam." }
                                                )
                                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    },
                                    onRemove = {
                                        viewModel.removeFriend(rec.pairId) { msg ->
                                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                )
                            }
                        }

                        if (outgoingRequests.isNotEmpty()) {
                            item { SectionEyebrow("SENT INVITES (${outgoingRequests.size})") }
                            items(outgoingRequests, key = { "out_${it.pairId}" }) { rec ->
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = tokens.surfaceElevated,
                                    border = BorderStroke(0.65.dp, tokens.borderSubtle),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            UserAvatarCircle(rec.receiverAvatarUrl, rec.receiverUsername, 38.dp)
                                            Column {
                                                Text(
                                                    text = "@${rec.receiverUsername}",
                                                    fontFamily = poppinsFamily,
                                                    fontSize = 14.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    color = tokens.textPrimary
                                                )
                                                Text(
                                                    text = "Pending invitation",
                                                    fontFamily = InterFontFamily,
                                                    fontSize = 11.5.sp,
                                                    color = tokens.textMuted
                                                )
                                            }
                                        }
                                        TextButton(onClick = {
                                            viewModel.removeFriend(rec.pairId) { msg ->
                                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                            }
                                        }) {
                                            Text("Cancel", color = tokens.textSecondary, fontSize = 12.sp)
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        // TAB 1: Jam / Listen Together from anywhere
                        activeJam?.let { jam ->
                            item {
                                ActiveJamCard(
                                    jam = jam,
                                    myUid = myUid,
                                    onlineUids = jamOnlineUids,
                                    connectionMode = jamConnectionMode,
                                    onCopyCode = {
                                        val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        cb.setPrimaryClip(ClipData.newPlainText("Jam Code", jam.code))
                                        Toast.makeText(context, "Jam code copied!", Toast.LENGTH_SHORT).show()
                                    },
                                    onShare = {
                                        val shareText = "Join my EcoDot Jam!\nRoom code: ${jam.code}\nOpen EcoDot → Friends & Jam → Join with code."
                                        context.startActivity(
                                            Intent.createChooser(
                                                Intent(Intent.ACTION_SEND).apply {
                                                    type = "text/plain"
                                                    putExtra(Intent.EXTRA_TEXT, shareText)
                                                },
                                                "Invite to Jam"
                                            )
                                        )
                                    },
                                    onSyncNow = {
                                        viewModel.pushCurrentTrackToJam()
                                        Toast.makeText(context, "Synced current track", Toast.LENGTH_SHORT).show()
                                    },
                                    onSkipOrVote = {
                                        viewModel.skipOrVoteSkipJam { msg ->
                                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    onKickMember = { uid, uname -> kickTarget = uid to uname },
                                    onTransferHost = { uid, uname -> transferTarget = uid to uname },
                                    onLeaveOrEnd = {
                                        viewModel.leaveOrEndActiveJam { msg ->
                                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                )
                            }
                            // Collaborative Jam Queue
                            item {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    SectionEyebrow("SHARED QUEUE (${jamQueue.size})")
                                    TextButton(
                                        onClick = { showAddSongSheet = true },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                                    ) {
                                        Icon(SimpIcons.Add, contentDescription = null, tint = tokens.accent, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Add song", color = tokens.accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                            if (jamQueue.isEmpty()) {
                                item {
                                    EmptyHintCard(
                                        title = "Queue is empty",
                                        subtitle = "Anyone in this Jam can add songs and upvote what plays next."
                                    )
                                }
                            } else {
                                items(jamQueue, key = { "jq_${it.id}" }) { qItem ->
                                    JamQueueRowCard(
                                        item = qItem,
                                        myUid = myUid,
                                        canRemove = jam.isHost(myUid) || qItem.addedByUid == myUid,
                                        onVote = { viewModel.toggleJamQueueVote(qItem) },
                                        onRemove = {
                                            viewModel.removeJamQueueItem(qItem.id) { msg ->
                                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    )
                                }
                            }
                            if (acceptedFriends.isNotEmpty()) {
                                item { SectionEyebrow("INVITE FRIENDS TO THIS JAM") }
                                items(acceptedFriends, key = { "jam_inv_${it.pairId}" }) { rec ->
                                    val fUid = rec.friendUid(myUid)
                                    val fName = rec.friendUsername(myUid)
                                    val inRoom = fUid in jam.memberUids
                                    val invited = fUid in jam.invitedUids
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = tokens.surfaceElevated,
                                        border = BorderStroke(0.65.dp, tokens.borderSubtle),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                UserAvatarCircle(rec.friendAvatarUrl(myUid), fName, 36.dp)
                                                Text(
                                                    text = "@$fName",
                                                    fontFamily = poppinsFamily,
                                                    fontSize = 13.5.sp,
                                                    color = tokens.textPrimary
                                                )
                                            }
                                            TextButton(
                                                enabled = isVerifiedAccount && !inRoom && !invited,
                                                onClick = {
                                                    viewModel.inviteFriendToActiveJam(fUid) { msg ->
                                                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                                    }
                                                }
                                            ) {
                                                Text(
                                                    text = when {
                                                        inRoom -> "Joined"
                                                        invited -> "Invited"
                                                        !isVerifiedAccount -> "Verify"
                                                        else -> "Invite"
                                                    },
                                                    color = if (!isVerifiedAccount || inRoom || invited) tokens.textMuted else tokens.accent,
                                                    fontWeight = FontWeight.SemiBold,
                                                    fontSize = 12.5.sp
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        } ?: run {
                            item {
                                Surface(
                                    shape = RoundedCornerShape(20.dp),
                                    color = tokens.surfaceElevated,
                                    border = BorderStroke(0.75.dp, tokens.borderSubtle),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(18.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Text(
                                            text = "Start a Secure Jam",
                                            fontFamily = poppinsFamily,
                                            fontSize = 17.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = tokens.textPrimary
                                        )
                                        Text(
                                            text = "Listen in sync with friends anywhere in the world. Sessions use private invite-only room codes and expire after 24 hours.",
                                            fontFamily = InterFontFamily,
                                            fontSize = 12.sp,
                                            color = tokens.textSecondary,
                                            lineHeight = 17.sp
                                        )
                                        Button(
                                            enabled = isVerifiedAccount,
                                            onClick = {
                                                viewModel.startJamSession(inviteFriendUid = null) { res ->
                                                    val msg = res.fold(
                                                        onSuccess = { "Jam ${it.code} is live!" },
                                                        onFailure = { it.localizedMessage ?: "Couldn't start Jam." }
                                                    )
                                                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                                }
                                            },
                                            shape = CircleShape,
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = tokens.accent,
                                                contentColor = tokens.onAccent
                                            ),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(48.dp)
                                        ) {
                                            Icon(SimpIcons.Groups, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text("Start Host Jam", fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                            }
                        }

                        // Join by code
                        item {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = tokens.surfaceElevated,
                                border = BorderStroke(0.7.dp, tokens.borderSubtle),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = "JOIN WITH ROOM CODE",
                                        fontFamily = InterFontFamily,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 1.2.sp,
                                        color = tokens.textMuted
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedTextField(
                                            value = joinCode,
                                            onValueChange = {
                                                joinCode = it.uppercase().filter { c -> c in 'A'..'Z' || c in '0'..'9' }.take(12)
                                            },
                                            placeholder = { Text("8-character code") },
                                            singleLine = true,
                                            shape = RoundedCornerShape(14.dp),
                                            colors = fieldColors,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Button(
                                            enabled = joinCode.length >= 6 && joiningCode == null,
                                            onClick = {
                                                val targetCode = joinCode
                                                joiningCode = targetCode
                                                viewModel.joinJamByCode(targetCode) { res ->
                                                    joiningCode = null
                                                    val msg = res.fold(
                                                        onSuccess = {
                                                            joinCode = ""
                                                            "Joined @${it.hostUsername}'s Jam!"
                                                        },
                                                        onFailure = { it.localizedMessage ?: "Could not join Jam." }
                                                    )
                                                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                                }
                                            },
                                            shape = RoundedCornerShape(14.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = tokens.accent,
                                                contentColor = tokens.onAccent
                                            ),
                                            modifier = Modifier.height(52.dp)
                                        ) {
                                            Text(
                                                text = if (joiningCode == joinCode && joinCode.isNotEmpty()) "Joining..." else "Join",
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (jamInvites.isNotEmpty()) {
                            item { SectionEyebrow("LIVE JAM INVITES (${jamInvites.size})") }
                            items(jamInvites, key = { "ji_${it.code}" }) { invite ->
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = tokens.surfaceElevated,
                                    border = BorderStroke(0.75.dp, tokens.accent.copy(alpha = 0.4f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                            Text(
                                                text = "@${invite.hostUsername}'s Jam",
                                                fontFamily = poppinsFamily,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = tokens.textPrimary
                                            )
                                            Text(
                                                text = invite.currentTrackTitle.ifBlank { "Code ${invite.code}" },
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
                                                        onSuccess = { "Joined Jam ${it.code}!" },
                                                        onFailure = { it.localizedMessage ?: "Couldn't join Jam." }
                                                    )
                                                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                                }
                                            },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = tokens.accent,
                                                contentColor = tokens.onAccent
                                            ),
                                            shape = CircleShape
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
                    }
                }
            }
        }

        if (showAddSongSheet && activeJam != null) {
            JamAddSongSheet(
                currentTrack = currentTrack,
                viewModel = viewModel,
                onAddTrack = { track ->
                    viewModel.addTrackToJamQueue(track) { msg ->
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    }
                    showAddSongSheet = false
                },
                onDismiss = { showAddSongSheet = false }
            )
        }

        kickTarget?.let { (targetUid, targetName) ->
            AlertDialog(
                onDismissRequest = { kickTarget = null },
                containerColor = tokens.surfaceElevated,
                title = { Text("Remove @$targetName?", color = tokens.textPrimary, fontFamily = poppinsFamily) },
                text = {
                    Text(
                        "@$targetName will be removed from this Jam and cannot rejoin this room code.",
                        color = tokens.textSecondary,
                        fontFamily = InterFontFamily,
                        fontSize = 13.sp
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        kickTarget = null
                        viewModel.kickJamMember(targetUid, targetName) { msg ->
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        }
                    }) {
                        Text("Remove", color = Color(0xFFFF6B6B), fontWeight = FontWeight.SemiBold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { kickTarget = null }) {
                        Text("Cancel", color = tokens.textSecondary)
                    }
                }
            )
        }

        transferTarget?.let { (newHostUid, newHostName) ->
            AlertDialog(
                onDismissRequest = { transferTarget = null },
                containerColor = tokens.surfaceElevated,
                title = { Text("Make @$newHostName host?", color = tokens.textPrimary, fontFamily = poppinsFamily) },
                text = {
                    Text(
                        "@$newHostName will control playback, skips, and members for this Jam.",
                        color = tokens.textSecondary,
                        fontFamily = InterFontFamily,
                        fontSize = 13.sp
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        transferTarget = null
                        viewModel.transferJamHost(newHostUid, newHostName) { msg ->
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        }
                    }) {
                        Text("Transfer", color = tokens.accent, fontWeight = FontWeight.SemiBold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { transferTarget = null }) {
                        Text("Cancel", color = tokens.textSecondary)
                    }
                }
            )
        }
    }
}

@Composable
private fun SocialTabPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalEcoDotThemeTokens.current
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(if (selected) tokens.textPrimary else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontFamily = InterFontFamily,
            fontSize = 12.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) Color.Black else tokens.textSecondary
        )
    }
}

@Composable
private fun SectionEyebrow(text: String) {
    val tokens = LocalEcoDotThemeTokens.current
    Text(
        text = text,
        fontFamily = InterFontFamily,
        fontSize = 10.5.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.3.sp,
        color = tokens.textMuted,
        modifier = Modifier.padding(top = 4.dp, start = 4.dp)
    )
}

@Composable
private fun EmptyHintCard(title: String, subtitle: String) {
    val tokens = LocalEcoDotThemeTokens.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = tokens.surfaceElevated,
        border = BorderStroke(0.65.dp, tokens.borderSubtle),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, fontFamily = poppinsFamily, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = tokens.textPrimary)
            Text(subtitle, fontFamily = InterFontFamily, fontSize = 12.sp, color = tokens.textSecondary, lineHeight = 16.sp)
        }
    }
}

@Composable
private fun UserAvatarCircle(url: String?, username: String, size: androidx.compose.ui.unit.Dp) {
    val tokens = LocalEcoDotThemeTokens.current
    val context = LocalContext.current
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(tokens.surfaceHighest),
        contentAlignment = Alignment.Center
    ) {
        if (!url.isNullOrBlank()) {
            AsyncImage(
                model = ImageRequest.Builder(context).data(url).size(128, 128).crossfade(true).build(),
                contentDescription = "@$username",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            val ch = username.removePrefix("@").firstOrNull()?.uppercaseChar()
            if (ch != null && ch.isLetterOrDigit()) {
                Text(ch.toString(), fontFamily = poppinsFamily, fontWeight = FontWeight.SemiBold, color = tokens.textPrimary)
            } else {
                Icon(SimpIcons.Person, contentDescription = null, tint = tokens.textMuted, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun VerifyEmailSocialBanner(
    isChecking: Boolean,
    onResend: () -> Unit,
    onRefresh: () -> Unit
) {
    val tokens = LocalEcoDotThemeTokens.current
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = tokens.surfaceElevated,
        border = BorderStroke(0.75.dp, tokens.accent.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Verify your email to invite & host",
                fontFamily = poppinsFamily,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = tokens.textPrimary
            )
            Text(
                text = "Only verified accounts can send friend invites, start a Jam, or invite friends to a Jam. You can still join a friend's room code.",
                fontFamily = InterFontFamily,
                fontSize = 12.sp,
                color = tokens.textSecondary,
                lineHeight = 16.sp
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onResend, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) {
                    Text("Resend email", color = tokens.accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                Button(
                    enabled = !isChecking,
                    onClick = onRefresh,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = tokens.accent,
                        contentColor = tokens.onAccent
                    ),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)
                ) {
                    Text(if (isChecking) "Checking..." else "I've verified", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun UserSearchResultCard(
    profile: PublicUserProfile,
    alreadyConnected: Boolean,
    canInvite: Boolean,
    onInvite: () -> Unit
) {
    val tokens = LocalEcoDotThemeTokens.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = tokens.surfaceElevated,
        border = BorderStroke(0.65.dp, tokens.borderSubtle),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                UserAvatarCircle(profile.avatarUrl, profile.username, 42.dp)
                Text(
                    text = "@${profile.username}",
                    fontFamily = poppinsFamily,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = tokens.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Button(
                enabled = !alreadyConnected && canInvite,
                onClick = onInvite,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = tokens.accent,
                    contentColor = tokens.onAccent
                ),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Text(
                    text = when {
                        alreadyConnected -> "Added"
                        !canInvite -> "Verify"
                        else -> "Invite"
                    },
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun IncomingRequestCard(
    record: FriendshipRecord,
    onAccept: () -> Unit,
    onDecline: () -> Unit
) {
    val tokens = LocalEcoDotThemeTokens.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = tokens.surfaceElevated,
        border = BorderStroke(0.75.dp, tokens.accent.copy(alpha = 0.35f)),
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
                UserAvatarCircle(record.senderAvatarUrl, record.senderUsername, 40.dp)
                Column {
                    Text(
                        text = "@${record.senderUsername}",
                        fontFamily = poppinsFamily,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = tokens.textPrimary
                    )
                    Text(
                        text = "Wants to be friends",
                        fontFamily = InterFontFamily,
                        fontSize = 11.5.sp,
                        color = tokens.textSecondary
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                IconButton(
                    onClick = onDecline,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(tokens.surface)
                ) {
                    Icon(SimpIcons.Close, contentDescription = "Decline", tint = tokens.textSecondary, modifier = Modifier.size(18.dp))
                }
                IconButton(
                    onClick = onAccept,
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

@Composable
private fun FriendRowCard(
    record: FriendshipRecord,
    myUid: String,
    hasActiveJam: Boolean,
    canInviteOrHost: Boolean,
    onJamAction: () -> Unit,
    onRemove: () -> Unit
) {
    val tokens = LocalEcoDotThemeTokens.current
    val uname = record.friendUsername(myUid)
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = tokens.surfaceElevated,
        border = BorderStroke(0.65.dp, tokens.borderSubtle),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                UserAvatarCircle(record.friendAvatarUrl(myUid), uname, 42.dp)
                Column {
                    Text(
                        text = "@$uname",
                        fontFamily = poppinsFamily,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = tokens.textPrimary
                    )
                    Text(
                        text = "Friend",
                        fontFamily = InterFontFamily,
                        fontSize = 11.sp,
                        color = tokens.textMuted
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(enabled = canInviteOrHost, onClick = onJamAction) {
                    Text(
                        text = if (hasActiveJam) "Invite Jam" else "Start Jam",
                        color = if (canInviteOrHost) tokens.accent else tokens.textMuted,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                IconButton(onClick = onRemove) {
                    Icon(SimpIcons.Close, contentDescription = "Remove friend", tint = tokens.textMuted, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ActiveJamCard(
    jam: JamSessionState,
    myUid: String,
    onlineUids: Set<String>,
    connectionMode: JamConnectionMode,
    onCopyCode: () -> Unit,
    onShare: () -> Unit,
    onSyncNow: () -> Unit,
    onSkipOrVote: () -> Unit,
    onKickMember: (String, String) -> Unit,
    onTransferHost: (String, String) -> Unit,
    onLeaveOrEnd: () -> Unit
) {
    val tokens = LocalEcoDotThemeTokens.current
    val isHost = jam.isHost(myUid)
    val effectiveOnline = remember(onlineUids, myUid) { onlineUids + myUid }
    val skipNeeded = jam.skipVotesNeeded(effectiveOnline.size.coerceAtLeast(1))
    val hasSkipVote = jam.hasVotedSkip(myUid)
    val statusColor = when (connectionMode) {
        JamConnectionMode.LIVE_WS -> Color(0xFF34D399)
        JamConnectionMode.CONNECTING -> tokens.accent
        else -> Color(0xFFFBBF24)
    }
    val statusLabel = when (connectionMode) {
        JamConnectionMode.LIVE_WS -> "Live"
        JamConnectionMode.CONNECTING -> "Connecting"
        else -> "Syncing"
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = tokens.surfaceElevated,
        border = BorderStroke(0.9.dp, tokens.accent.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = if (isHost) "HOSTING JAM" else "IN JAM WITH @${jam.hostUsername}",
                            fontFamily = InterFontFamily,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.2.sp,
                            color = tokens.accent
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(statusColor.copy(alpha = 0.14f))
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(statusColor)
                            )
                            Text(
                                text = statusLabel,
                                fontFamily = InterFontFamily,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = statusColor
                            )
                        }
                    }
                    Text(
                        text = jam.code,
                        fontFamily = poppinsFamily,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        color = tokens.textPrimary
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    IconButton(
                        onClick = onShare,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(tokens.surface)
                    ) {
                        Icon(SimpIcons.Share, contentDescription = "Share code", tint = tokens.textPrimary, modifier = Modifier.size(18.dp))
                    }
                    Button(
                        onClick = onCopyCode,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = tokens.accent,
                            contentColor = tokens.onAccent
                        )
                    ) {
                        Text("Copy", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            if (jam.currentTrackTitle.isNotBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(tokens.surface)
                        .padding(10.dp)
                ) {
                    Icon(SimpIcons.MusicNote, contentDescription = null, tint = tokens.accent, modifier = Modifier.size(18.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = jam.currentTrackTitle,
                            fontFamily = poppinsFamily,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = tokens.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = jam.currentTrackArtist.ifBlank { "Now playing in Jam" },
                            fontFamily = InterFontFamily,
                            fontSize = 11.5.sp,
                            color = tokens.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Surface(
                        onClick = onSkipOrVote,
                        shape = CircleShape,
                        color = if (isHost || hasSkipVote) tokens.accent else tokens.surfaceElevated,
                        border = BorderStroke(0.65.dp, if (isHost || hasSkipVote) tokens.accent else tokens.borderSubtle)
                    ) {
                        Text(
                            text = if (isHost) "Skip" else "Skip ${jam.skipVoteUids.size}/$skipNeeded",
                            fontFamily = InterFontFamily,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isHost || hasSkipVote) tokens.onAccent else tokens.textPrimary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            // Members list with live online dots & host controls
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "LISTENING (${jam.memberUids.size}/12)",
                    fontFamily = InterFontFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.1.sp,
                    color = tokens.textMuted
                )
                jam.memberUids.forEachIndexed { idx, uid ->
                    val uname = jam.memberUsernames.getOrElse(idx) { "listener" }
                    val isOnline = uid in effectiveOnline
                    val memberIsHost = uid == jam.hostUid
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(tokens.surface.copy(alpha = 0.6f))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(if (isOnline) Color(0xFF34D399) else tokens.textMuted.copy(alpha = 0.45f))
                            )
                            Text(
                                text = "@$uname",
                                fontFamily = InterFontFamily,
                                fontSize = 12.5.sp,
                                fontWeight = if (memberIsHost) FontWeight.SemiBold else FontWeight.Medium,
                                color = tokens.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (memberIsHost) {
                                Text(
                                    text = "HOST",
                                    fontFamily = InterFontFamily,
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = tokens.accent,
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(tokens.accent.copy(alpha = 0.14f))
                                        .padding(horizontal = 6.dp, vertical = 1.dp)
                                )
                            }
                        }
                        if (isHost && uid != myUid) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                TextButton(
                                    onClick = { onTransferHost(uid, uname) },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                    modifier = Modifier.height(28.dp)
                                ) {
                                    Text("Make host", fontSize = 11.sp, color = tokens.accent, fontWeight = FontWeight.SemiBold)
                                }
                                IconButton(
                                    onClick = { onKickMember(uid, uname) },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(SimpIcons.Close, contentDescription = "Remove @$uname", tint = Color(0xFFFF6B6B), modifier = Modifier.size(15.dp))
                                }
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                TextButton(onClick = onSyncNow) {
                    Text("Sync track", color = tokens.accent, fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp)
                }
                TextButton(onClick = onLeaveOrEnd) {
                    Text(
                        text = if (isHost) "End Jam" else "Leave Jam",
                        color = Color(0xFFFF6B6B),
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.5.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun JamQueueRowCard(
    item: JamQueueItem,
    myUid: String,
    canRemove: Boolean,
    onVote: () -> Unit,
    onRemove: () -> Unit
) {
    val tokens = LocalEcoDotThemeTokens.current
    val context = LocalContext.current
    val voted = item.hasVoted(myUid)
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = tokens.surfaceElevated,
        border = BorderStroke(0.65.dp, if (voted) tokens.accent.copy(alpha = 0.4f) else tokens.borderSubtle),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(tokens.surfaceHighest),
                contentAlignment = Alignment.Center
            ) {
                if (!item.artUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = ImageRequest.Builder(context).data(item.artUrl).size(96, 96).crossfade(true).build(),
                        contentDescription = item.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(SimpIcons.MusicNote, contentDescription = null, tint = tokens.textMuted, modifier = Modifier.size(18.dp))
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    fontFamily = poppinsFamily,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = tokens.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = buildString {
                        if (item.artist.isNotBlank()) append(item.artist)
                        if (item.addedByUsername.isNotBlank()) {
                            if (isNotEmpty()) append(" · ")
                            append("@${item.addedByUsername}")
                        }
                    },
                    fontFamily = InterFontFamily,
                    fontSize = 11.sp,
                    color = tokens.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Surface(
                onClick = onVote,
                shape = CircleShape,
                color = if (voted) tokens.accent else tokens.surface,
                border = BorderStroke(0.65.dp, if (voted) tokens.accent else tokens.borderSubtle)
            ) {
                Text(
                    text = "▲ ${item.voteCount}",
                    fontFamily = InterFontFamily,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (voted) tokens.onAccent else tokens.textPrimary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
            if (canRemove) {
                IconButton(onClick = onRemove, modifier = Modifier.size(30.dp)) {
                    Icon(SimpIcons.Delete, contentDescription = "Remove from queue", tint = tokens.textMuted, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun JamAddSongSheet(
    currentTrack: Track?,
    viewModel: MusicViewModel,
    onAddTrack: (Track) -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = LocalEcoDotThemeTokens.current
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Track>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = tokens.surfaceElevated,
        contentColor = tokens.textPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Add song to Jam queue",
                fontFamily = poppinsFamily,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                color = tokens.textPrimary
            )
            if (currentTrack != null && currentTrack.id.isNotBlank()) {
                Surface(
                    onClick = { onAddTrack(currentTrack) },
                    shape = RoundedCornerShape(14.dp),
                    color = tokens.surface,
                    border = BorderStroke(0.7.dp, tokens.accent.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text("NOW PLAYING", fontFamily = InterFontFamily, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = tokens.accent)
                            Text(currentTrack.title, fontFamily = poppinsFamily, fontSize = 13.5.sp, color = tokens.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(currentTrack.artist, fontFamily = InterFontFamily, fontSize = 11.5.sp, color = tokens.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Icon(SimpIcons.Add, contentDescription = "Add current track", tint = tokens.accent)
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search songs...") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                )
                Button(
                    enabled = query.trim().length >= 2 && !searching,
                    onClick = {
                        searching = true
                        viewModel.searchCustomMatchForItem(query.trim()) { list ->
                            searching = false
                            results = list
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.accent, contentColor = tokens.onAccent),
                    modifier = Modifier.height(52.dp)
                ) {
                    Text(if (searching) "..." else "Go", fontWeight = FontWeight.SemiBold)
                }
            }
            LazyColumn(
                modifier = Modifier.heightIn(max = 320.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(results, key = { "js_${it.id}" }) { track ->
                    Surface(
                        onClick = { onAddTrack(track) },
                        shape = RoundedCornerShape(12.dp),
                        color = tokens.surface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(tokens.surfaceHighest),
                                contentAlignment = Alignment.Center
                            ) {
                                if (!track.albumArtUri.isNullOrBlank()) {
                                    AsyncImage(
                                        model = ImageRequest.Builder(context).data(track.albumArtUri).size(96, 96).build(),
                                        contentDescription = track.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Icon(SimpIcons.MusicNote, contentDescription = null, tint = tokens.textMuted, modifier = Modifier.size(16.dp))
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(track.title, fontFamily = poppinsFamily, fontSize = 13.sp, color = tokens.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(track.artist, fontFamily = InterFontFamily, fontSize = 11.sp, color = tokens.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Icon(SimpIcons.Add, contentDescription = "Add", tint = tokens.accent, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
        }
    }
}
