package com.example.ecodot.domain.model

import androidx.compose.runtime.Immutable

@Immutable
data class AdvancedUserProfile(
    val firstName: String = "",
    val lastName: String = "",
    val country: String = "",
    val countryCode: String = "",
    val city: String = "",
    val pincode: String = "",
    val updatedAtMs: Long = 0L
)

@Immutable
data class PublicUserProfile(
    val uid: String,
    val username: String,
    val avatarUrl: String? = null,
    val isOnline: Boolean = false,
    val lastActiveAtMs: Long = 0L,
    val topVibe: String = "",
    val currentGenres: List<String> = emptyList()
) {
    fun isCurrentlyOnline(nowMs: Long = System.currentTimeMillis(), maxAgeMs: Long = 10L * 60L * 1000L): Boolean =
        isOnline && lastActiveAtMs > 0L && (nowMs - lastActiveAtMs) in 0L..maxAgeMs
}

object FriendPresenceMatcher {
    /**
     * Builds a warm, zero-PII friend-online reminder message highlighting shared music taste or vibe.
     */
    fun describeSharedVibe(
        myGenres: List<String>,
        friendGenres: List<String>,
        myVibe: String,
        friendVibe: String
    ): String {
        val myNorm = myGenres.map { it.trim() }.filter { it.isNotEmpty() }.associateBy { it.lowercase() }
        val sharedGenres = friendGenres
            .map { it.trim() }
            .filter { it.isNotEmpty() && myNorm.containsKey(it.lowercase()) }
            .distinctBy { it.lowercase() }
            .take(2)
        if (sharedGenres.isNotEmpty()) {
            val label = sharedGenres.joinToString(" & ")
            return "Same $label taste — hop into a Jam together!"
        }
        if (myVibe.isNotBlank() && friendVibe.isNotBlank() && myVibe.equals(friendVibe, ignoreCase = true)) {
            return "Vibing to $friendVibe right now — start a Jam together!"
        }
        if (friendVibe.isNotBlank()) {
            return "Online with $friendVibe vibes — invite them to listen together!"
        }
        val firstFriendGenre = friendGenres.firstOrNull { it.isNotBlank() }
        if (firstFriendGenre != null) {
            return "Into $firstFriendGenre right now — listen together in a Jam!"
        }
        return "Online on EcoDot right now — start a Jam and listen together!"
    }
}

enum class FriendshipStatus {
    PENDING,
    ACCEPTED,
    DECLINED;

    companion object {
        fun fromWire(raw: String?): FriendshipStatus = when (raw?.lowercase()) {
            "accepted" -> ACCEPTED
            "declined" -> DECLINED
            else -> PENDING
        }
    }
}

@Immutable
data class FriendshipRecord(
    val pairId: String,
    val senderUid: String,
    val receiverUid: String,
    val senderUsername: String,
    val receiverUsername: String,
    val senderAvatarUrl: String? = null,
    val receiverAvatarUrl: String? = null,
    val status: FriendshipStatus,
    val createdAtMs: Long = 0L,
    val updatedAtMs: Long = 0L
) {
    fun friendUid(myUid: String): String =
        if (senderUid == myUid) receiverUid else senderUid

    fun friendUsername(myUid: String): String =
        if (senderUid == myUid) receiverUsername else senderUsername

    fun friendAvatarUrl(myUid: String): String? =
        if (senderUid == myUid) receiverAvatarUrl else senderAvatarUrl

    fun isIncomingFor(myUid: String): Boolean =
        status == FriendshipStatus.PENDING && receiverUid == myUid

    fun isOutgoingFor(myUid: String): Boolean =
        status == FriendshipStatus.PENDING && senderUid == myUid
}

enum class JamConnectionMode {
    DISCONNECTED,
    CONNECTING,
    LIVE_WS,
    FALLBACK_POLL
}

@Immutable
data class JamQueueItem(
    val id: String,
    val trackId: String,
    val title: String,
    val artist: String = "",
    val album: String = "",
    val artUrl: String? = null,
    val durationMs: Long = 0L,
    val addedByUid: String = "",
    val addedByUsername: String = "",
    val votes: List<String> = emptyList(),
    val addedAtMs: Long = 0L
) {
    val voteCount: Int get() = votes.size
    fun hasVoted(uid: String): Boolean = uid.isNotBlank() && uid in votes
}

@Immutable
data class JamSessionState(
    val code: String,
    val hostUid: String,
    val hostUsername: String,
    val active: Boolean,
    val memberUids: List<String>,
    val memberUsernames: List<String>,
    val invitedUids: List<String>,
    val currentTrackId: String = "",
    val currentTrackTitle: String = "",
    val currentTrackArtist: String = "",
    val currentTrackAlbum: String = "",
    val currentTrackArtUrl: String? = null,
    val currentTrackDurationMs: Long = 0L,
    val positionMs: Long = 0L,
    val isPlaying: Boolean = false,
    val updatedAtMs: Long = 0L,
    val expiresAtMs: Long = 0L,
    val skipVoteUids: List<String> = emptyList(),
    val kickedUids: List<String> = emptyList()
) {
    fun isHost(myUid: String): Boolean = hostUid == myUid
    fun isMember(myUid: String): Boolean = myUid in memberUids
    fun isInvitedOnly(myUid: String): Boolean = myUid in invitedUids && myUid !in memberUids
    fun isKicked(myUid: String): Boolean = myUid in kickedUids
    fun hasVotedSkip(myUid: String): Boolean = myUid.isNotBlank() && myUid in skipVoteUids

    fun skipVotesNeeded(onlineMemberCount: Int = memberUids.size): Int {
        val activeCount = onlineMemberCount.coerceAtLeast(1).coerceAtMost(memberUids.size.coerceAtLeast(1))
        return if (activeCount <= 1) 1 else (activeCount + 1) / 2
    }

    fun shouldAdvanceBySkipVote(onlineMemberCount: Int = memberUids.size): Boolean =
        skipVoteUids.size >= skipVotesNeeded(onlineMemberCount)
}
