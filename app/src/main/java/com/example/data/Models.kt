package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.Exclude
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val username: String = "",
    val bio: String = "",
    val photoUrl: String = "",
    val phoneHint: String = "",
    val phonePublicConsent: Boolean = false,
    val language: String = "en",
    val themeMode: String = "system",
    val lastSeenPrivacy: String = "everyone",
    val onlineStatusPrivacy: String = "everyone",
    val profilePhotoPrivacy: String = "everyone",
    val aboutPrivacy: String = "everyone",
    val callPrivacy: String = "everyone",
    val readReceiptsEnabled: Boolean = true,
    val twoStepEnabled: Boolean = false,
    val passkeyEnabled: Boolean = false,
    val appLockEnabled: Boolean = false,
    val notificationsEnabled: Boolean = true,
    val groupNotificationsEnabled: Boolean = true,
    val callNotificationsEnabled: Boolean = true,
    val vibrationEnabled: Boolean = true,
    val callVibrationEnabled: Boolean = true,
    val popupNotificationsEnabled: Boolean = true,
    val muteAllNotifications: Boolean = false,
    val callRingtone: String = "Callify Pulse",
    val enterToSend: Boolean = false,
    val mediaVisibility: Boolean = true,
    val chatTheme: String = "gold",
    val appTheme: String = "gold",
    val fontSize: String = "normal",
    val autoDownloadPhotos: Boolean = true,
    val autoDownloadVideos: Boolean = false,
    val autoDownloadDocs: Boolean = true,
    val dataSaverEnabled: Boolean = false,
    val lowDataCallsEnabled: Boolean = false,
    val mutedStatusOwners: List<String> = emptyList(),
    val disappearingDefaultHours: Long = 0L,
    val suspended: Boolean = false,
    val banned: Boolean = false,
    val presence: String = "online",
    val lastBackupAt: Timestamp? = null,
    @ServerTimestamp val lastSeenAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DirectoryEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val username: String = "",
    val bio: String = "",
    val photoUrl: String = "",
    val phonePublicConsent: Boolean = false,
    val phone: String = "",
    val phoneDigits: String = "",
    val presence: String = "offline",
    val searchable: Boolean = true,
    val qrTokenHash: String = "",
    @ServerTimestamp val lastSeenAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AdminRecord(
    @DocumentId val id: String = "",
    val adminUid: String = "",
    val grantedBy: String = "",
    val roleLabel: String = "Admin",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Chat(
    @DocumentId val id: String = "",
    val chatType: String = "direct",
    val title: String = "",
    val description: String = "",
    val avatarUrl: String = "",
    val memberUids: List<String> = emptyList(),
    val adminUids: List<String> = emptyList(),
    val createdBy: String = "",
    val lastMessageText: String = "",
    val lastMessageSenderId: String = "",
    @ServerTimestamp val lastMessageAt: Timestamp? = null,
    val mutedBy: List<String> = emptyList(),
    val archivedBy: List<String> = emptyList(),
    val pinnedMessageId: String = "",
    val disappearingHours: Long = 0L,
    val wallpaperKey: String = "default",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Message(
    @DocumentId val id: String = "",
    val chatId: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val messageType: String = "text",
    val text: String = "",
    val mediaLabel: String = "",
    val mediaUrl: String = "",
    val storagePath: String = "",
    val mediaMime: String = "",
    val mediaSizeBytes: Long = 0L,
    val transferMode: String = "",
    val transferStatus: String = "",
    val transferId: String = "",
    val mediaSha256: String = "",
    val mediaDurationSec: Long = 0L,
    val replyToId: String = "",
    val replyPreview: String = "",
    val forwarded: Boolean = false,
    val edited: Boolean = false,
    val deleted: Boolean = false,
    val starredBy: List<String> = emptyList(),
    val reactions: List<String> = emptyList(),
    val deliveredBy: List<String> = emptyList(),
    val readBy: List<String> = emptyList(),
    val memberUids: List<String> = emptyList(),
    val pollOptions: List<String> = emptyList(),
    val pollVotes: List<String> = emptyList(),
    val eventTimeLabel: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
    @get:Exclude val isPendingWrite: Boolean = false
)

@Keep
@IgnoreExtraProperties
data class TypingIndicator(
    @DocumentId val id: String = "",
    val uid: String = "",
    val displayName: String = "",
    val typingActive: Boolean = false,
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StatusUpdate(
    @DocumentId val id: String = "",
    val ownerId: String = "",
    val ownerName: String = "",
    val ownerAvatarUrl: String = "",
    val statusType: String = "text",
    val content: String = "",
    val caption: String = "",
    val mediaDataUrl: String = "",
    val isOfficial: Boolean = false,
    val officialCategory: String = "",
    val bgHex: String = "#008069",
    val privacy: String = "everyone",
    val viewerUids: List<String> = emptyList(),
    val reactedBy: List<String> = emptyList(),
    val reactionCount: Long = 0L,
    val musicTitle: String = "",
    val musicArtist: String = "",
    val musicUrl: String = "",
    val musicLicense: String = "",
    val musicStartMs: Long = 0L,
    val musicEndMs: Long = 0L,
    val musicVolumePct: Long = 80L,
    val expiresAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Community(
    @DocumentId val id: String = "",
    val kind: String = "channel",
    val name: String = "",
    val description: String = "",
    val visibility: String = "public",
    val ownerId: String = "",
    val adminUids: List<String> = emptyList(),
    val memberUids: List<String> = emptyList(),
    val followerCount: Long = 1L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CommunityPost(
    @DocumentId val id: String = "",
    val communityId: String = "",
    val authorId: String = "",
    val authorName: String = "",
    val content: String = "",
    val visibility: String = "public",
    val memberUids: List<String> = emptyList(),
    val reactedBy: List<String> = emptyList(),
    val reactionCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CallRecord(
    @DocumentId val id: String = "",
    val callerId: String = "",
    val callerName: String = "",
    val calleeIds: List<String> = emptyList(),
    val participantUids: List<String> = emptyList(),
    val callType: String = "voice",
    val status: String = "ringing",
    val durationSeconds: Long = 0L,
    val offerSdp: String = "",
    val offerType: String = "",
    val answerSdp: String = "",
    val answerType: String = "",
    val connectionState: String = "new",
    val endedBy: String = "",
    val deletedBy: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class IceCandidateRecord(
    @DocumentId val id: String = "",
    val callId: String = "",
    val senderUid: String = "",
    val sdpMid: String = "",
    val sdpMLineIndex: Int = 0,
    val candidate: String = "",
    val participantUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MediaTransfer(
    @DocumentId val id: String = "",
    val chatId: String = "",
    val messageId: String = "",
    val senderId: String = "",
    val receiverId: String = "",
    val memberUids: List<String> = emptyList(),
    val mediaType: String = "",
    val fileName: String = "",
    val mediaMime: String = "",
    val mediaSizeBytes: Long = 0L,
    val mediaSha256: String = "",
    val status: String = "offering",
    val offerSdp: String = "",
    val offerType: String = "",
    val answerSdp: String = "",
    val answerType: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class TransferIceCandidateRecord(
    @DocumentId val id: String = "",
    val transferId: String = "",
    val senderUid: String = "",
    val sdpMid: String = "",
    val sdpMLineIndex: Int = 0,
    val candidate: String = "",
    val participantUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Report(
    @DocumentId val id: String = "",
    val reporterId: String = "",
    val targetUid: String = "",
    val targetType: String = "user",
    val reason: String = "",
    val details: String = "",
    val status: String = "open",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PlatformSettings(
    @DocumentId val id: String = "",
    val announcement: String = "",
    val maintenanceMode: Boolean = false,
    val allowNewGroups: Boolean = true,
    val allowPublicChannels: Boolean = true,
    val maxUploadMb: Long = 25L,
    val updatedBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AuditLog(
    @DocumentId val id: String = "",
    val actorUid: String = "",
    val action: String = "",
    val targetId: String = "",
    val summary: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ContactEntry(
    @DocumentId val id: String = "",
    val contactUid: String = "",
    val displayName: String = "",
    val username: String = "",
    val phone: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BlockedEntry(
    @DocumentId val id: String = "",
    val blockedUid: String = "",
    val displayName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FriendRequest(
    @DocumentId val id: String = "",
    val requestId: String = "",
    val fromUid: String = "",
    val fromName: String = "",
    val fromUsername: String = "",
    val fromPhotoUrl: String = "",
    val toUid: String = "",
    val toName: String = "",
    val toUsername: String = "",
    val participantUids: List<String> = emptyList(),
    val status: String = "pending", // pending, accepted, rejected, cancelled
    val qrVerified: Boolean = false,
    val qrTokenHash: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

/**
 * Pure deterministic ID & policy validator for duplicate-free Friend Requests.
 */
object FriendRequestPolicy {
    fun deterministicId(uidA: String, uidB: String): String {
        val sorted = listOf(uidA.trim(), uidB.trim()).sorted()
        return "${sorted[0]}__${sorted[1]}"
    }

    fun validateSend(
        senderUid: String,
        targetUid: String,
        targetQrTokenHash: String,
        scannedToken: String,
        existingStatus: String?,
        isBlockedBySender: Boolean,
        isBlockedByTarget: Boolean
    ): String? {
        if (senderUid.isBlank()) return "Authentication required."
        if (targetUid.isBlank()) return "Target user not found."
        if (senderUid == targetUid) return "You cannot send a friend request to yourself."
        if (isBlockedBySender || isBlockedByTarget) return "Cannot connect with a blocked user."
        if (existingStatus == "pending") return "Friend request already pending."
        if (existingStatus == "accepted") return "You are already friends."
        if (scannedToken.isNotBlank() && targetQrTokenHash.isNotBlank()) {
            if (!com.example.util.QrCodeUtil.verifyTokenAgainstHash(scannedToken, targetQrTokenHash)) {
                return "This QR code has expired or was regenerated. Please ask for the latest QR."
            }
        }
        return null
    }
}

