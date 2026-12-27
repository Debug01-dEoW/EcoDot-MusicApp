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
    val avatarUrl: String? = null
)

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
    val expiresAtMs: Long = 0L
) {
    fun isHost(myUid: String): Boolean = hostUid == myUid
    fun isMember(myUid: String): Boolean = myUid in memberUids
    fun isInvitedOnly(myUid: String): Boolean = myUid in invitedUids && myUid !in memberUids
}
