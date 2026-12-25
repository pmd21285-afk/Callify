package com.example.data

import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.Date

class CallifyRepository(private val db: FirebaseFirestore) {

    private val auth = Firebase.auth

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    private fun sanitizeId(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(120).ifBlank { "item" }

    // --- PROFILE & DIRECTORY ---

    suspend fun ensureUserProfile(user: FirebaseUser): Result<Unit> {
        val uid = user.uid
        val userRef = db.collection("users").document(uid)
        val dirRef = db.collection("directory").document(uid)
        return try {
            val existingUser = userRef.get().await()
            val rawDisplayName = (user.displayName ?: "Callify User").trim().take(80)
            val displayName = CallifyIdentityResolver.sanitizePublicText(rawDisplayName, "Callify User")
            val username = CallifyIdentityResolver.generatePrivacySafeUsername(displayName, uid)
            val uniqueUsername = if (!existingUser.exists()) {
                claimUniqueUsernameForNewUser(uid, username)
            } else {
                existingUser.getString("username").orEmpty().ifBlank { claimUniqueUsernameForNewUser(uid, username) }
            }
            val photoUrl = user.photoUrl?.toString()?.take(580) ?: ""

            if (!existingUser.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to displayName,
                    "username" to uniqueUsername,
                    "bio" to "Hey there! I am using Callify.",
                    "photoUrl" to photoUrl,
                    "phoneHint" to (user.phoneNumber?.take(40) ?: ""),
                    "phonePublicConsent" to false,
                    "language" to "en",
                    "themeMode" to "dark",
                    "appTheme" to "gold",
                    "chatTheme" to "gold",
                    "fontSize" to "normal",
                    "lastSeenPrivacy" to "everyone",
                    "onlineStatusPrivacy" to "everyone",
                    "profilePhotoPrivacy" to "everyone",
                    "aboutPrivacy" to "everyone",
                    "callPrivacy" to "everyone",
                    "readReceiptsEnabled" to true,
                    "twoStepEnabled" to false,
                    "passkeyEnabled" to false,
                    "appLockEnabled" to false,
                    "notificationsEnabled" to true,
                    "groupNotificationsEnabled" to true,
                    "callNotificationsEnabled" to true,
                    "vibrationEnabled" to true,
                    "callVibrationEnabled" to true,
                    "popupNotificationsEnabled" to true,
                    "muteAllNotifications" to false,
                    "callRingtone" to "Callify Pulse",
                    "enterToSend" to false,
                    "mediaVisibility" to true,
                    "autoDownloadPhotos" to true,
                    "autoDownloadVideos" to false,
                    "autoDownloadDocs" to true,
                    "dataSaverEnabled" to false,
                    "lowDataCallsEnabled" to false,
                    "mutedStatusOwners" to emptyList<String>(),
                    "disappearingDefaultHours" to 0L,
                    "suspended" to false,
                    "banned" to false,
                    "presence" to "online",
                    "lastSeenAt" to FieldValue.serverTimestamp(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                userRef.set(payload).await()
            } else {
                userRef.update(
                    mapOf(
                        "presence" to "online",
                        "lastSeenAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            val existingDir = dirRef.get().await()
            if (!existingDir.exists()) {
                val dirPayload = mutableMapOf<String, Any>(
                    "userId" to uid,
                    "displayName" to displayName,
                    "username" to uniqueUsername,
                    "bio" to "Hey there! I am using Callify.",
                    "photoUrl" to photoUrl,
                    "phonePublicConsent" to false,
                    "phone" to "",
                    "phoneDigits" to "",
                    "presence" to "online",
                    "searchable" to true,
                    "lastSeenAt" to FieldValue.serverTimestamp(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                dirRef.set(dirPayload).await()
            } else {
                val dirUpdates = mutableMapOf<String, Any>(
                    "presence" to "online",
                    "lastSeenAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                val hasExplicitConsent = existingDir.getBoolean("phonePublicConsent") == true
                if (!hasExplicitConsent) {
                    val existingPhone = existingDir.getString("phone").orEmpty()
                    val existingDigits = existingDir.getString("phoneDigits").orEmpty()
                    if (existingPhone.isNotBlank() || existingDigits.isNotBlank() || existingDir.get("phonePublicConsent") == null) {
                        dirUpdates["phonePublicConsent"] = false
                        dirUpdates["phone"] = ""
                        dirUpdates["phoneDigits"] = ""
                    }
                }
                dirRef.update(dirUpdates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, userRef.path)
            Result.failure(e)
        }
    }

    fun observeProfile(uid: String): Flow<UserProfile?> =
        db.collection("users").document(uid)
            .snapshots()
            .map { it.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }

    fun observeDirectory(): Flow<List<DirectoryEntry>> =
        db.collection("directory")
            .whereEqualTo("searchable", true)
            .snapshots()
            .map { snap ->
                snap.toObjects(DirectoryEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .map { CallifyIdentityResolver.sanitizePublicDirectoryEntry(it) }
            }

    suspend fun getDirectoryEntry(userId: String): DirectoryEntry? {
        val cleanId = userId.trim()
        if (cleanId.isBlank()) return null
        return try {
            val snap = db.collection("directory").document(cleanId).get().await()
            snap.toObject(DirectoryEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?.let { CallifyIdentityResolver.sanitizePublicDirectoryEntry(it) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    fun observePlatformSettings(): Flow<PlatformSettings?> =
        db.collection("platform_settings").document(CallifyConstants.GLOBAL_SETTINGS_ID)
            .snapshots()
            .map { it.toObject(PlatformSettings::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }

    suspend fun checkIsAdmin(uid: String): Boolean {
        if (CallifyConstants.isSuperAdminUser(auth.currentUser)) return true
        return try {
            db.collection("admins").document(uid).get().await().exists()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }

    private suspend fun claimUniqueUsernameForNewUser(uid: String, preferred: String): String {
        val base = CallifyIdentityResolver.normalizeUsername(preferred).take(26).ifBlank { "usr_${uid.take(6)}" }
        val candidates = listOf(base, "${base}_${uid.take(4)}", "${base}_${uid.take(6)}")
        for (candidate in candidates) {
            if (!CallifyIdentityResolver.isValidUsername(candidate)) continue
            val ref = db.collection("usernames").document(candidate)
            val claimed = runCatching {
                val snap = ref.get().await()
                if (!snap.exists()) {
                    ref.set(mapOf("uid" to uid, "createdAt" to FieldValue.serverTimestamp())).await()
                    true
                } else {
                    snap.getString("uid") == uid
                }
            }.getOrDefault(false)
            if (claimed) return candidate
        }
        return "${base}_${uid.take(6)}".take(32)
    }

    suspend fun updateProfile(
        displayName: String,
        username: String,
        bio: String,
        photoUrl: String? = null
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val cleanName = CallifyIdentityResolver.sanitizePublicText(displayName).take(80)
        val rawUsername = username.trim()
        if (CallifyIdentityResolver.containsEmail(displayName) || CallifyIdentityResolver.containsEmail(rawUsername) || CallifyIdentityResolver.containsEmail(bio)) {
            return Result.failure(IllegalArgumentException("Email addresses cannot be added to your public name, username, or bio."))
        }
        val cleanUser = CallifyIdentityResolver.normalizeUsername(rawUsername)
        val cleanBio = CallifyIdentityResolver.stripEmailAddresses(bio).take(250)
        if (cleanName.isBlank() || !CallifyIdentityResolver.isValidUsername(cleanUser)) {
            return Result.failure(IllegalArgumentException("Name is required and username must be 3-32 valid characters."))
        }
        return try {
            val userDocRef = db.collection("users").document(uid)
            val oldUsername = runCatching {
                userDocRef.get().await().getString("username").orEmpty().trim().lowercase()
            }.getOrDefault("")

            // Atomically reserve unique username if changed (best-effort safe migration for legacy users)
            if (cleanUser != oldUsername) {
                val newRef = db.collection("usernames").document(cleanUser)
                val existingClaim = runCatching { newRef.get().await() }.getOrNull()
                if (existingClaim != null && existingClaim.exists() && existingClaim.getString("uid") != uid) {
                    return Result.failure(IllegalStateException("Username @$cleanUser is already taken. Please choose another."))
                }
                val otherDir = runCatching {
                    db.collection("directory").whereEqualTo("username", cleanUser).limit(2).get().await()
                }.getOrNull()
                if (otherDir != null && otherDir.documents.any { it.id != uid }) {
                    return Result.failure(IllegalStateException("Username @$cleanUser is already in use. Please choose another."))
                }
                runCatching {
                    newRef.set(
                        mapOf(
                            "uid" to uid,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
                if (oldUsername.isNotBlank()) {
                    runCatching {
                        val oldRef = db.collection("usernames").document(oldUsername)
                        if (oldRef.get().await().getString("uid") == uid) {
                            oldRef.delete().await()
                        }
                    }
                }
            }

            val updates = mutableMapOf<String, Any>(
                "displayName" to cleanName,
                "username" to cleanUser,
                "bio" to cleanBio,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!photoUrl.isNullOrBlank()) updates["photoUrl"] = photoUrl.take(88_000)
            userDocRef.update(updates).await()
            val dirRef = db.collection("directory").document(uid)
            if (dirRef.get().await().exists()) {
                dirRef.update(updates).await()
            } else {
                val dirPayload = updates + mapOf(
                    "userId" to uid,
                    "searchable" to true,
                    "presence" to "online",
                    "createdAt" to FieldValue.serverTimestamp()
                )
                dirRef.set(dirPayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid")
            Result.failure(e)
        }
    }

    suspend fun updatePreferences(updates: Map<String, Any>): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return try {
            val payload = updates + ("updatedAt" to FieldValue.serverTimestamp())
            db.collection("users").document(uid).update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid")
            Result.failure(e)
        }
    }

    suspend fun updatePhoneNumber(
        phone: String,
        allowPublicDirectory: Boolean = false
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val cleanPhone = phone.trim().take(40)
        if (CallifyIdentityResolver.containsEmail(cleanPhone)) {
            return Result.failure(IllegalArgumentException("Email addresses cannot be stored as a phone number."))
        }
        val digits = cleanPhone.filter { it.isDigit() }.take(24)
        val consent = allowPublicDirectory && cleanPhone.isNotBlank() && digits.length >= 4
        return try {
            val now = FieldValue.serverTimestamp()
            db.collection("users").document(uid).update(
                mapOf(
                    "phoneHint" to cleanPhone,
                    "phonePublicConsent" to consent,
                    "updatedAt" to now
                )
            ).await()
            db.collection("directory").document(uid).update(
                mapOf(
                    "phonePublicConsent" to consent,
                    "phone" to if (consent) cleanPhone else "",
                    "phoneDigits" to if (consent) digits else "",
                    "updatedAt" to now
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "directory/$uid")
            Result.failure(e)
        }
    }

    suspend fun setPresenceOffline(uid: String) {
        try {
            val payload = mapOf(
                "presence" to "offline",
                "lastSeenAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("users").document(uid).update(payload).await()
            db.collection("directory").document(uid).update(payload).await()
        } catch (_: Exception) {
            // Non-fatal during background/sign-out transition
        }
    }

    suspend fun updateFcmToken(uid: String, deviceId: String, token: String) {
        val cleanUid = uid.trim()
        val cleanDeviceId = sanitizeId(deviceId)
        val cleanToken = token.trim().take(300)
        if (cleanUid.isBlank() || cleanDeviceId.isBlank() || cleanToken.length < 10) return
        val model = "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}".trim().take(80)
        val payload = mapOf(
            "deviceId" to cleanDeviceId,
            "fcmToken" to cleanToken,
            "platform" to "android",
            "deviceModel" to model,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        try {
            db.collection("users").document(cleanUid)
                .collection("devices").document(cleanDeviceId)
                .set(payload)
                .await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/$cleanUid/devices/$cleanDeviceId")
        }
    }

    suspend fun removeDeviceFcmToken(uid: String, deviceId: String) {
        val cleanUid = uid.trim()
        val cleanDeviceId = sanitizeId(deviceId)
        if (cleanUid.isBlank() || cleanDeviceId.isBlank()) return
        try {
            db.collection("users").document(cleanUid)
                .collection("devices").document(cleanDeviceId)
                .delete()
                .await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "users/$cleanUid/devices/$cleanDeviceId")
        }
    }

    // --- CHATS & MESSAGES ---

    fun observeChats(uid: String): Flow<List<Chat>> =
        db.collection("chats")
            .whereArrayContains("memberUids", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(Chat::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.lastMessageAt ?: it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
            }

    fun observeMessages(chatId: String, uid: String): Flow<List<Message>> =
        db.collection("chats").document(chatId).collection("messages")
            .whereArrayContains("memberUids", uid)
            .snapshots(com.google.firebase.firestore.MetadataChanges.INCLUDE)
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    doc.toObject(Message::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?.copy(isPendingWrite = doc.metadata.hasPendingWrites())
                }.sortedBy { it.createdAt ?: Timestamp(0, 0) }
            }

    fun observeTyping(chatId: String, uid: String): Flow<List<TypingIndicator>> =
        db.collection("chats").document(chatId).collection("typing")
            .whereArrayContains("memberUids", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(TypingIndicator::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }

    private fun friendlyChatError(err: Throwable, fallback: String): String {
        val fs = err.unwrapFirestoreError()
        return if (fs is com.google.firebase.firestore.FirebaseFirestoreException) {
            when (fs.code) {
                com.google.firebase.firestore.FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                    "Couldn't access this conversation. Please make sure you're signed in and part of the chat, then try again."
                com.google.firebase.firestore.FirebaseFirestoreException.Code.UNAVAILABLE,
                com.google.firebase.firestore.FirebaseFirestoreException.Code.DEADLINE_EXCEEDED ->
                    "Network connection is unstable. Please check your internet and retry."
                com.google.firebase.firestore.FirebaseFirestoreException.Code.UNAUTHENTICATED ->
                    "Your session expired. Please sign in again."
                else -> fallback
            }
        } else {
            err.message?.takeIf { !it.contains("PERMISSION_DENIED", ignoreCase = true) } ?: fallback
        }
    }

    private suspend fun findExistingDirectChatId(uid: String, peerUid: String, preferredId: String): String? {
        val snap = db.collection("chats")
            .whereArrayContains("memberUids", uid)
            .get()
            .await()
        snap.documents.firstOrNull { it.id == preferredId }?.let { return it.id }
        return snap.documents.firstOrNull { doc ->
            val type = doc.getString("chatType")
            val members = (doc.get("memberUids") as? List<*>)?.filterIsInstance<String>().orEmpty()
            type == "direct" && if (peerUid == uid) {
                members.size == 1 && members.contains(uid)
            } else {
                members.size == 2 && members.contains(uid) && members.contains(peerUid)
            }
        }?.id
    }

    suspend fun getOrCreateDirectChat(peer: DirectoryEntry, selfName: String): Result<String> {
        return try {
            val uid = requireUserId()
            if (peer.userId.isBlank()) {
                return Result.failure(IllegalArgumentException("Invalid Callify account selected."))
            }
            val sorted = listOf(uid, peer.userId).sorted()
            val chatId = sanitizeId("dm_${sorted[0].take(18)}_${sorted[1].take(18)}")
            val docRef = db.collection("chats").document(chatId)

            // Query via allowed `list` rule (`memberUids` array-contains) instead of `get()` on a
            // potentially non-existent document (which triggers PERMISSION_DENIED when resource == null).
            findExistingDirectChatId(uid, peer.userId, chatId)?.let { existingId ->
                return Result.success(existingId)
            }

            val safeChatAvatar = if (peer.photoUrl.startsWith("https://")) peer.photoUrl.take(580) else ""
            val payload = mapOf(
                "chatType" to "direct",
                "title" to peer.displayName.ifBlank { selfName }.ifBlank { "Direct Chat" }.take(100),
                "description" to peer.bio.take(300),
                "avatarUrl" to safeChatAvatar,
                "memberUids" to sorted.distinct(),
                "adminUids" to listOf(uid),
                "createdBy" to uid,
                "lastMessageText" to "Conversation started",
                "lastMessageSenderId" to uid,
                "lastMessageAt" to FieldValue.serverTimestamp(),
                "mutedBy" to emptyList<String>(),
                "archivedBy" to emptyList<String>(),
                "disappearingHours" to 0L,
                "wallpaperKey" to "default",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            try {
                docRef.set(payload).await()
                Result.success(chatId)
            } catch (createErr: CancellationException) {
                throw createErr
            } catch (createErr: Exception) {
                // Handle simultaneous creation race if the peer created the same DM doc moments earlier
                findExistingDirectChatId(uid, peer.userId, chatId)?.let { existingId ->
                    return Result.success(existingId)
                }
                handleFirestoreError(createErr, OperationType.CREATE, "chats/$chatId")
                Result.failure(IllegalStateException(friendlyChatError(createErr, "Couldn't open this conversation right now."), createErr))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "chats")
            Result.failure(IllegalStateException(friendlyChatError(e, "Couldn't open this conversation right now."), e))
        }
    }

    suspend fun createGroupChat(title: String, description: String, memberIds: List<String>): Result<String> {
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim().take(100)
            if (cleanTitle.isBlank()) return Result.failure(IllegalArgumentException("Group name is required."))
            val members = (memberIds + uid).distinct().take(50)
            val docRef = db.collection("chats").document()
            val payload = mapOf(
                "chatType" to "group",
                "title" to cleanTitle,
                "description" to description.trim().take(300),
                "avatarUrl" to "",
                "memberUids" to members,
                "adminUids" to listOf(uid),
                "createdBy" to uid,
                "lastMessageText" to "Group created",
                "lastMessageSenderId" to uid,
                "lastMessageAt" to FieldValue.serverTimestamp(),
                "mutedBy" to emptyList<String>(),
                "archivedBy" to emptyList<String>(),
                "disappearingHours" to 0L,
                "wallpaperKey" to "default",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "chats")
            Result.failure(e)
        }
    }

    suspend fun addMembersToGroup(chat: Chat, newMemberIds: List<String>): Result<Int> {
        return try {
            val uid = requireUserId()
            val cleanNew = newMemberIds.filter { it.isNotBlank() && it !in chat.memberUids }.distinct()
            if (cleanNew.isEmpty()) return Result.success(0)
            val merged = (chat.memberUids + uid + cleanNew).distinct().take(50)
            val addedCount = merged.size - chat.memberUids.distinct().size
            db.collection("chats").document(chat.id).update(
                mapOf(
                    "memberUids" to merged,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(addedCount.coerceAtLeast(0))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "chats/${chat.id}")
            Result.failure(e)
        }
    }

    fun newMessageId(chatId: String): String =
        db.collection("chats").document(chatId).collection("messages").document().id

    fun newTransferId(): String =
        db.collection("mediaTransfers").document().id

    suspend fun sendMessage(
        chat: Chat,
        senderName: String,
        text: String,
        messageType: String = "text",
        mediaLabel: String? = null,
        mediaUrl: String? = null,
        storagePath: String? = null,
        mediaMime: String? = null,
        mediaSizeBytes: Long? = null,
        messageId: String? = null,
        transferMode: String? = null,
        transferStatus: String? = null,
        transferId: String? = null,
        mediaSha256: String? = null,
        mediaDurationSec: Long? = null,
        replyTo: Message? = null,
        forwarded: Boolean = false,
        pollOptions: List<String> = emptyList(),
        eventTimeLabel: String? = null
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            if (uid !in chat.memberUids) {
                return Result.failure(IllegalStateException("You are not a participant in this conversation."))
            }
            val cleanText = text.trim().take(2000)
            val cleanUrl = mediaUrl?.trim()?.takeIf { it.startsWith("https://") }?.take(1200)
            if (cleanText.isBlank() && mediaLabel.isNullOrBlank() && cleanUrl.isNullOrBlank()) {
                return Result.failure(IllegalArgumentException("Message cannot be empty."))
            }
            val col = db.collection("chats").document(chat.id).collection("messages")
            val msgRef = if (!messageId.isNullOrBlank()) col.document(sanitizeId(messageId)) else col.document()
            val payload = mutableMapOf<String, Any?>(
                "chatId" to chat.id,
                "senderId" to uid,
                "senderName" to senderName.ifBlank { "User" }.take(80),
                "messageType" to messageType,
                "text" to cleanText.ifBlank { mediaLabel ?: "" },
                "mediaLabel" to mediaLabel?.take(300),
                "mediaUrl" to cleanUrl,
                "storagePath" to storagePath?.take(400)?.takeIf { it.isNotBlank() },
                "mediaMime" to mediaMime?.take(120)?.takeIf { it.isNotBlank() },
                "mediaSizeBytes" to mediaSizeBytes?.coerceIn(0L, 104857600L)?.takeIf { it > 0L },
                "transferMode" to transferMode?.takeIf { it in setOf("p2p_webrtc", "cloud") },
                "transferStatus" to transferStatus?.takeIf {
                    it in setOf("offering", "transferring", "delivered", "failed_offline", "cancelled")
                },
                "transferId" to transferId?.take(128)?.takeIf { it.isNotBlank() },
                "mediaSha256" to mediaSha256?.take(128)?.takeIf { it.isNotBlank() },
                "mediaDurationSec" to mediaDurationSec?.coerceIn(0L, 86400L)?.takeIf { it > 0L },
                "replyToId" to replyTo?.id?.takeIf { it.isNotBlank() },
                "replyPreview" to replyTo?.text?.take(120)?.takeIf { it.isNotBlank() },
                "forwarded" to forwarded,
                "edited" to false,
                "deleted" to false,
                "starredBy" to emptyList<String>(),
                "reactions" to emptyList<String>(),
                "deliveredBy" to emptyList<String>(),
                "readBy" to listOf(uid),
                "memberUids" to chat.memberUids.take(50),
                "pollOptions" to pollOptions.take(6).takeIf { it.isNotEmpty() },
                "pollVotes" to emptyList<String>().takeIf { pollOptions.isNotEmpty() },
                "eventTimeLabel" to eventTimeLabel?.take(80),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            val msgTask = msgRef.set(payload)
            val preview = when (messageType) {
                "voice" -> "Voice message"
                "image" -> "Photo"
                "video" -> "Video"
                "document" -> "Document: ${mediaLabel ?: "file"}"
                "sticker" -> cleanText.ifBlank { "Sticker" }
                "location" -> "Location"
                "poll" -> "Poll: $cleanText"
                "event" -> "Event: $cleanText"
                "call_event" -> cleanText.ifBlank { "Call" }
                else -> cleanText
            }.take(500)

            val chatUpdateTask = db.collection("chats").document(chat.id).update(
                mapOf(
                    "lastMessageText" to preview,
                    "lastMessageSenderId" to uid,
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            // Wait briefly for server ack when online; when offline, Firestore persists both
            // writes to local disk cache immediately and syncs automatically upon reconnect
            // using the exact client messageId (no duplicate sends).
            kotlinx.coroutines.withTimeoutOrNull(1800L) {
                msgTask.await()
                chatUpdateTask.await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "chats/${chat.id}/messages")
            Result.failure(e)
        }
    }

    suspend fun updateMessageTransferStatus(
        chatId: String,
        messageId: String,
        transferStatus: String
    ): Result<Unit> = try {
        requireUserId()
        if (transferStatus !in setOf("offering", "transferring", "delivered", "failed_offline", "cancelled")) {
            return Result.failure(IllegalArgumentException("Invalid transferStatus: $transferStatus"))
        }
        db.collection("chats").document(chatId).collection("messages").document(messageId)
            .update(
                mapOf(
                    "transferStatus" to transferStatus,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "chats/$chatId/messages/$messageId/transferStatus")
        Result.failure(e)
    }

    suspend fun updateMessage(chatId: String, messageId: String, updates: Map<String, Any>): Result<Unit> =
        try {
            requireUserId()
            db.collection("chats").document(chatId).collection("messages").document(messageId)
                .update(updates + ("updatedAt" to FieldValue.serverTimestamp())).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "chats/$chatId/messages/$messageId")
            Result.failure(e)
        }

    suspend fun updateChat(chatId: String, updates: Map<String, Any>): Result<Unit> =
        try {
            requireUserId()
            db.collection("chats").document(chatId)
                .update(updates + ("updatedAt" to FieldValue.serverTimestamp())).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "chats/$chatId")
            Result.failure(e)
        }

    suspend fun markMessagesDelivered(chatId: String, messageIds: List<String>) {
        val uid = auth.currentUser?.uid ?: return
        if (messageIds.isEmpty()) return
        val col = db.collection("chats").document(chatId).collection("messages")
        messageIds.distinct().take(25).forEach { msgId ->
            try {
                col.document(msgId).update(
                    mapOf(
                        "deliveredBy" to FieldValue.arrayUnion(uid),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } catch (_: Exception) {
                // Non-fatal delivery receipt update
            }
        }
    }

    suspend fun markLatestIncomingMessagesDelivered(chatId: String) {
        val uid = auth.currentUser?.uid ?: return
        try {
            val snap = db.collection("chats").document(chatId).collection("messages")
                .whereArrayContains("memberUids", uid)
                .get()
                .await()
            val pendingIds = snap.documents.mapNotNull { doc ->
                val senderId = doc.getString("senderId").orEmpty()
                val delivered = (doc.get("deliveredBy") as? List<*>)?.filterIsInstance<String>().orEmpty()
                if (senderId.isNotBlank() && senderId != uid && uid !in delivered) doc.id else null
            }
            if (pendingIds.isNotEmpty()) {
                markMessagesDelivered(chatId, pendingIds)
            }
        } catch (_: Exception) {
            // Non-fatal background delivery ack
        }
    }

    suspend fun markMessagesRead(chatId: String, messageIds: List<String>, includeReadReceipt: Boolean) {
        val uid = auth.currentUser?.uid ?: return
        if (messageIds.isEmpty()) return
        val col = db.collection("chats").document(chatId).collection("messages")
        messageIds.distinct().take(25).forEach { msgId ->
            try {
                val updates = mutableMapOf<String, Any>(
                    "deliveredBy" to FieldValue.arrayUnion(uid),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (includeReadReceipt) {
                    updates["readBy"] = FieldValue.arrayUnion(uid)
                }
                col.document(msgId).update(updates).await()
            } catch (_: Exception) {
                // Non-fatal read receipt update
            }
        }
    }

    suspend fun logCallEventMessage(
        peerUid: String,
        selfName: String,
        callType: String,
        status: String,
        durationSeconds: Long
    ) {
        try {
            val uid = auth.currentUser?.uid ?: return
            if (peerUid.isBlank() || peerUid == uid) return
            val sorted = listOf(uid, peerUid).sorted()
            val preferredChatId = sanitizeId("dm_${sorted[0].take(18)}_${sorted[1].take(18)}")
            val chatId = findExistingDirectChatId(uid, peerUid, preferredChatId) ?: return
            val isVideo = callType.contains("video")
            val kindLabel = if (isVideo) "Video call" else "Voice call"
            val outcomeLabel = when {
                status == "rejected" -> "Call declined"
                status == "missed" -> "No answer"
                durationSeconds > 0L -> {
                    val h = durationSeconds / 3600
                    val m = (durationSeconds % 3600) / 60
                    val s = durationSeconds % 60
                    if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
                }
                else -> "Ended"
            }
            val msgRef = db.collection("chats").document(chatId).collection("messages").document()
            msgRef.set(
                mapOf(
                    "chatId" to chatId,
                    "senderId" to uid,
                    "senderName" to selfName.ifBlank { "Callify User" }.take(80),
                    "messageType" to "call_event",
                    "text" to "$kindLabel • $outcomeLabel",
                    "mediaLabel" to if (isVideo) "video" else "voice",
                    "mediaDurationSec" to durationSeconds.coerceIn(0L, 86400L),
                    "forwarded" to false,
                    "edited" to false,
                    "deleted" to false,
                    "starredBy" to emptyList<String>(),
                    "reactions" to emptyList<String>(),
                    "deliveredBy" to emptyList<String>(),
                    "readBy" to listOf(uid),
                    "memberUids" to sorted.distinct(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            db.collection("chats").document(chatId).update(
                mapOf(
                    "lastMessageText" to "$kindLabel • $outcomeLabel".take(500),
                    "lastMessageSenderId" to uid,
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (_: Exception) {
            // Non-fatal call log bubble
        }
    }

    suspend fun setTyping(chat: Chat, displayName: String, typingActive: Boolean) {
        try {
            val uid = auth.currentUser?.uid ?: return
            db.collection("chats").document(chat.id).collection("typing").document(uid)
                .set(
                    mapOf(
                        "uid" to uid,
                        "displayName" to displayName.take(80).ifBlank { "User" },
                        "typingActive" to typingActive,
                        "memberUids" to chat.memberUids.take(50),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
        } catch (_: Exception) {
            // Non-fatal typing signal
        }
    }

    // --- STATUS UPDATES ---

    fun observePublicStatuses(): Flow<List<StatusUpdate>> =
        db.collection("statuses")
            .whereEqualTo("privacy", "everyone")
            .snapshots()
            .map { it.toObjects(StatusUpdate::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }

    fun observeMyStatuses(uid: String): Flow<List<StatusUpdate>> =
        db.collection("statuses")
            .whereEqualTo("ownerId", uid)
            .snapshots()
            .map { it.toObjects(StatusUpdate::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }

    suspend fun createStatus(
        ownerName: String,
        ownerAvatarUrl: String,
        statusType: String,
        content: String,
        bgHex: String,
        privacy: String,
        caption: String = "",
        mediaDataUrl: String = "",
        isOfficial: Boolean = false,
        officialCategory: String = "",
        musicTitle: String = "",
        musicArtist: String = "",
        musicUrl: String = "",
        musicLicense: String = "",
        musicStartMs: Long = 0L,
        musicEndMs: Long = 0L,
        musicVolumePct: Long = 80L
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            val clean = content.trim().take(500)
            if (clean.isBlank()) return Result.failure(IllegalArgumentException("Status text cannot be empty."))
            val expires = Timestamp(Date(System.currentTimeMillis() + 24L * 60 * 60 * 1000))
            val payload = mutableMapOf<String, Any>(
                "ownerId" to uid,
                "ownerName" to ownerName.take(80).ifBlank { "User" },
                "ownerAvatarUrl" to ownerAvatarUrl.take(88_000),
                "statusType" to statusType,
                "content" to clean,
                "caption" to caption.trim().take(500),
                "bgHex" to bgHex,
                "privacy" to privacy,
                "viewerUids" to emptyList<String>(),
                "reactedBy" to emptyList<String>(),
                "reactionCount" to 0L,
                "expiresAt" to expires,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (mediaDataUrl.isNotBlank() && mediaDataUrl.length <= 260_000) {
                payload["mediaDataUrl"] = mediaDataUrl
            }
            if (isOfficial) {
                payload["isOfficial"] = true
                if (officialCategory.isNotBlank()) {
                    payload["officialCategory"] = officialCategory.trim().take(60)
                }
            }
            if (musicUrl.startsWith("https://") && musicUrl.length <= 1200) {
                payload["musicTitle"] = musicTitle.trim().take(120)
                payload["musicArtist"] = musicArtist.trim().take(80)
                payload["musicUrl"] = musicUrl.trim()
                payload["musicLicense"] = musicLicense.trim().take(60)
                payload["musicStartMs"] = musicStartMs.coerceIn(0L, 3_600_000L)
                payload["musicEndMs"] = musicEndMs.coerceIn(0L, 3_600_000L)
                payload["musicVolumePct"] = musicVolumePct.coerceIn(0L, 100L)
            }
            db.collection("statuses").document().set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "statuses")
            Result.failure(e)
        }
    }

    suspend fun markStatusViewedOrReact(status: StatusUpdate, react: Boolean): Result<Unit> {
        return try {
            val uid = requireUserId()
            val viewers = (status.viewerUids + uid).distinct().take(100)
            val reacted = if (react) {
                if (uid in status.reactedBy) status.reactedBy - uid else (status.reactedBy + uid).take(100)
            } else {
                status.reactedBy
            }
            db.collection("statuses").document(status.id).update(
                mapOf(
                    "viewerUids" to viewers,
                    "reactedBy" to reacted,
                    "reactionCount" to reacted.size.toLong(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "statuses/${status.id}")
            Result.failure(e)
        }
    }

    // --- COMMUNITIES & CHANNELS ---

    fun observePublicCommunities(): Flow<List<Community>> =
        db.collection("communities")
            .whereEqualTo("visibility", "public")
            .snapshots()
            .map { it.toObjects(Community::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }

    fun observeMyCommunities(uid: String): Flow<List<Community>> =
        db.collection("communities")
            .whereArrayContains("memberUids", uid)
            .snapshots()
            .map { it.toObjects(Community::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }

    fun observeCommunityPosts(community: Community, uid: String): Flow<List<CommunityPost>> {
        val base = db.collection("communities").document(community.id).collection("posts")
        val query = if (community.visibility == "public") {
            base.whereEqualTo("visibility", "public")
        } else {
            base.whereArrayContains("memberUids", uid)
        }
        return query.snapshots().map { snap ->
            snap.toObjects(CommunityPost::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
        }
    }

    suspend fun createCommunity(kind: String, name: String, description: String, visibility: String): Result<Unit> {
        return try {
            val uid = requireUserId()
            val cleanName = name.trim().take(100)
            if (cleanName.isBlank()) return Result.failure(IllegalArgumentException("Name is required."))
            db.collection("communities").document().set(
                mapOf(
                    "kind" to kind,
                    "name" to cleanName,
                    "description" to description.trim().take(400),
                    "visibility" to visibility,
                    "ownerId" to uid,
                    "adminUids" to listOf(uid),
                    "memberUids" to listOf(uid),
                    "followerCount" to 1L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "communities")
            Result.failure(e)
        }
    }

    suspend fun toggleFollowCommunity(community: Community): Result<Unit> {
        return try {
            val uid = requireUserId()
            val updatedMembers = if (uid in community.memberUids) {
                if (community.ownerId == uid) community.memberUids else community.memberUids - uid
            } else {
                (community.memberUids + uid).distinct().take(100)
            }
            db.collection("communities").document(community.id).update(
                mapOf(
                    "memberUids" to updatedMembers,
                    "followerCount" to updatedMembers.size.toLong(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "communities/${community.id}")
            Result.failure(e)
        }
    }

    suspend fun createCommunityPost(community: Community, authorName: String, content: String): Result<Unit> {
        return try {
            val uid = requireUserId()
            val clean = content.trim().take(2000)
            if (clean.isBlank()) return Result.failure(IllegalArgumentException("Post cannot be empty."))
            db.collection("communities").document(community.id).collection("posts").document().set(
                mapOf(
                    "communityId" to community.id,
                    "authorId" to uid,
                    "authorName" to authorName.take(80).ifBlank { "User" },
                    "content" to clean,
                    "visibility" to community.visibility,
                    "memberUids" to community.memberUids.take(100),
                    "reactedBy" to emptyList<String>(),
                    "reactionCount" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "communities/${community.id}/posts")
            Result.failure(e)
        }
    }

    suspend fun togglePostReaction(post: CommunityPost): Result<Unit> {
        return try {
            val uid = requireUserId()
            val updated = if (uid in post.reactedBy) post.reactedBy - uid else (post.reactedBy + uid).take(100)
            db.collection("communities").document(post.communityId).collection("posts").document(post.id)
                .update(
                    mapOf(
                        "reactedBy" to updated,
                        "reactionCount" to updated.size.toLong(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "communities/${post.communityId}/posts/${post.id}")
            Result.failure(e)
        }
    }

    // --- CALLS ---

    fun observeCalls(uid: String): Flow<List<CallRecord>> =
        db.collection("calls")
            .whereArrayContains("participantUids", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(CallRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .filter { uid !in it.deletedBy }
                    .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }

    suspend fun deleteCallHistory(callId: String): Result<Unit> = try {
        val uid = requireUserId()
        db.collection("calls").document(callId).update(
            mapOf(
                "deletedBy" to FieldValue.arrayUnion(uid),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "calls/$callId")
        Result.failure(e)
    }

    suspend fun startCall(callerName: String, calleeIds: List<String>, callType: String): Result<String> {
        return try {
            val uid = requireUserId()
            val cleanCallees = calleeIds.filter { it.isNotBlank() && it != uid }.distinct().take(10)
            val participants = (cleanCallees + uid).distinct().take(12)
            val docRef = db.collection("calls").document()
            docRef.set(
                mapOf(
                    "callerId" to uid,
                    "callerName" to callerName.take(80).ifBlank { "Callify User" },
                    "calleeIds" to cleanCallees,
                    "participantUids" to participants,
                    "callType" to callType,
                    "status" to "ringing",
                    "connectionState" to "new",
                    "durationSeconds" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "calls")
            Result.failure(e)
        }
    }

    suspend fun saveOfferSdp(callId: String, offerSdp: String): Result<Unit> = try {
        requireUserId()
        db.collection("calls").document(callId).update(
            mapOf(
                "offerSdp" to offerSdp.take(25000),
                "offerType" to "offer",
                "connectionState" to "connecting",
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "calls/$callId/offer")
        Result.failure(e)
    }

    suspend fun saveAnswerSdp(callId: String, answerSdp: String): Result<Unit> = try {
        requireUserId()
        db.collection("calls").document(callId).update(
            mapOf(
                "answerSdp" to answerSdp.take(25000),
                "answerType" to "answer",
                "status" to "active",
                "connectionState" to "connecting",
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "calls/$callId/answer")
        Result.failure(e)
    }

    suspend fun updateCallConnectionState(callId: String, connectionState: String): Result<Unit> = try {
        requireUserId()
        val valid = connectionState in setOf("new", "connecting", "connected", "reconnecting", "disconnected", "failed", "closed")
        if (!valid) return Result.failure(IllegalArgumentException("Invalid connectionState: $connectionState"))
        db.collection("calls").document(callId).update(
            mapOf(
                "connectionState" to connectionState,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "calls/$callId/connectionState")
        Result.failure(e)
    }

    suspend fun endOrRejectCall(callId: String, status: String, durationSeconds: Long = 0L): Result<Unit> = try {
        val uid = requireUserId()
        db.collection("calls").document(callId).update(
            mapOf(
                "status" to status,
                "durationSeconds" to durationSeconds.coerceIn(0L, 86400L),
                "connectionState" to "closed",
                "endedBy" to uid,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "calls/$callId/end")
        Result.failure(e)
    }

    suspend fun addIceCandidate(
        callId: String,
        isCaller: Boolean,
        participantUids: List<String>,
        sdpMid: String,
        sdpMLineIndex: Int,
        candidate: String
    ): Result<Unit> = try {
        val uid = requireUserId()
        val sub = if (isCaller) "callerCandidates" else "calleeCandidates"
        val cleanParticipants = (participantUids + uid).filter { it.isNotBlank() }.distinct().take(12)
        db.collection("calls").document(callId).collection(sub).document().set(
            mapOf(
                "callId" to callId,
                "senderUid" to uid,
                "sdpMid" to sdpMid.take(64),
                "sdpMLineIndex" to sdpMLineIndex.coerceIn(0, 32),
                "candidate" to candidate.take(2000),
                "participantUids" to cleanParticipants,
                "createdAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "calls/$callId/ice")
        Result.failure(e)
    }

    fun observeIceCandidates(callId: String, fromCaller: Boolean, uid: String): Flow<List<IceCandidateRecord>> {
        val sub = if (fromCaller) "callerCandidates" else "calleeCandidates"
        return db.collection("calls").document(callId).collection(sub)
            .whereArrayContains("participantUids", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(IceCandidateRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
    }

    suspend fun updateCallStatus(callId: String, status: String, durationSeconds: Long = 0L): Result<Unit> =
        try {
            requireUserId()
            db.collection("calls").document(callId).update(
                mapOf(
                    "status" to status,
                    "durationSeconds" to durationSeconds.coerceIn(0L, 86400L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "calls/$callId")
            Result.failure(e)
        }

    suspend fun updateCallType(callId: String, callType: String): Result<Unit> = try {
        requireUserId()
        if (callType !in setOf("voice", "video", "group_voice", "group_video")) {
            return Result.failure(IllegalArgumentException("Invalid callType: $callType"))
        }
        db.collection("calls").document(callId).update(
            mapOf(
                "callType" to callType,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "calls/$callId/callType")
        Result.failure(e)
    }

    suspend fun addParticipantToCall(call: CallRecord, newUserId: String): Result<Unit> = try {
        requireUserId()
        val cleanUid = newUserId.trim()
        if (cleanUid.isBlank()) return Result.failure(IllegalArgumentException("Invalid user."))
        val updatedCallees = (call.calleeIds + cleanUid).distinct().take(10)
        val updatedParticipants = (call.participantUids + cleanUid).distinct().take(12)
        val nextType = when {
            updatedParticipants.size > 2 && call.callType == "voice" -> "group_voice"
            updatedParticipants.size > 2 && call.callType == "video" -> "group_video"
            else -> call.callType
        }
        db.collection("calls").document(call.id).update(
            mapOf(
                "calleeIds" to updatedCallees,
                "participantUids" to updatedParticipants,
                "callType" to nextType,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "calls/${call.id}/participants")
        Result.failure(e)
    }

    // --- ZERO-COST P2P WEBRTC MEDIA TRANSFER SIGNALING ---

    fun observeIncomingMediaTransfers(uid: String): Flow<List<MediaTransfer>> =
        db.collection("mediaTransfers")
            .whereEqualTo("receiverId", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(MediaTransfer::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }

    fun observeMediaTransfer(transferId: String): Flow<MediaTransfer?> =
        db.collection("mediaTransfers").document(transferId)
            .snapshots()
            .map { snap ->
                if (!snap.exists()) null
                else snap.toObject(MediaTransfer::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }

    suspend fun createMediaTransfer(
        transferId: String,
        chatId: String,
        messageId: String,
        receiverId: String,
        memberUids: List<String>,
        mediaType: String,
        fileName: String,
        mediaMime: String,
        mediaSizeBytes: Long,
        mediaSha256: String,
        offerSdp: String
    ): Result<Unit> = try {
        val uid = requireUserId()
        val cleanId = sanitizeId(transferId)
        val cleanMembers = (memberUids + uid + receiverId).filter { it.isNotBlank() }.distinct().take(50)
        val payload = mapOf(
            "chatId" to sanitizeId(chatId),
            "messageId" to sanitizeId(messageId),
            "senderId" to uid,
            "receiverId" to receiverId,
            "memberUids" to cleanMembers,
            "mediaType" to mediaType,
            "fileName" to fileName.take(200),
            "mediaMime" to mediaMime.take(120),
            "mediaSizeBytes" to mediaSizeBytes,
            "mediaSha256" to mediaSha256.take(64),
            "status" to "offering",
            "offerSdp" to offerSdp.take(25000),
            "offerType" to "offer",
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        db.collection("mediaTransfers").document(cleanId).set(payload).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "mediaTransfers/$transferId")
        Result.failure(e)
    }

    suspend fun saveTransferAnswerSdp(transferId: String, answerSdp: String): Result<Unit> = try {
        requireUserId()
        db.collection("mediaTransfers").document(sanitizeId(transferId)).update(
            mapOf(
                "answerSdp" to answerSdp.take(25000),
                "answerType" to "answer",
                "status" to "answered",
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "mediaTransfers/$transferId/answer")
        Result.failure(e)
    }

    suspend fun updateMediaTransferStatus(transferId: String, status: String): Result<Unit> = try {
        requireUserId()
        db.collection("mediaTransfers").document(sanitizeId(transferId)).update(
            mapOf(
                "status" to status,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "mediaTransfers/$transferId/status")
        Result.failure(e)
    }

    suspend fun addTransferIceCandidate(
        transferId: String,
        isSender: Boolean,
        participantUids: List<String>,
        sdpMid: String,
        sdpMLineIndex: Int,
        candidate: String
    ): Result<Unit> = try {
        val uid = requireUserId()
        val cleanId = sanitizeId(transferId)
        val sub = if (isSender) "callerCandidates" else "calleeCandidates"
        val cleanParticipants = participantUids.filter { it.isNotBlank() }.distinct().take(2)
        db.collection("mediaTransfers").document(cleanId).collection(sub).document().set(
            mapOf(
                "transferId" to cleanId,
                "senderUid" to uid,
                "sdpMid" to sdpMid.take(64),
                "sdpMLineIndex" to sdpMLineIndex.coerceIn(0, 32),
                "candidate" to candidate.take(2000),
                "participantUids" to cleanParticipants,
                "createdAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "mediaTransfers/$transferId/ice")
        Result.failure(e)
    }

    fun observeTransferIceCandidates(
        transferId: String,
        fromSender: Boolean,
        uid: String
    ): Flow<List<TransferIceCandidateRecord>> {
        val sub = if (fromSender) "callerCandidates" else "calleeCandidates"
        return db.collection("mediaTransfers").document(sanitizeId(transferId)).collection(sub)
            .whereArrayContains("participantUids", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(TransferIceCandidateRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
    }

    suspend fun cleanupMediaTransfer(transferId: String) {
        val uid = auth.currentUser?.uid ?: return
        val cleanId = sanitizeId(transferId)
        val docRef = db.collection("mediaTransfers").document(cleanId)
        try {
            listOf("callerCandidates", "calleeCandidates").forEach { sub ->
                try {
                    val cands = docRef.collection(sub)
                        .whereArrayContains("participantUids", uid)
                        .get()
                        .await()
                    cands.documents.forEach { d ->
                        try { d.reference.delete().await() } catch (_: Exception) {}
                    }
                } catch (_: Exception) {}
            }
            docRef.delete().await()
        } catch (_: Exception) {
            // Non-fatal cleanup
        }
    }

    // --- CONTACTS, BLOCKED & REPORTS ---

    fun observeContacts(uid: String): Flow<List<ContactEntry>> =
        db.collection("users").document(uid).collection("contacts")
            .snapshots()
            .map { it.toObjects(ContactEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }

    suspend fun addContact(displayName: String, username: String, phone: String, contactUid: String?): Result<Unit> {
        return try {
            val uid = requireUserId()
            val cleanName = CallifyIdentityResolver.sanitizePublicText(displayName).take(80)
            val safeUsername = CallifyIdentityResolver.sanitizePublicUsername(username).take(40)
            if (cleanName.isBlank()) return Result.failure(IllegalArgumentException("Name required"))
            val payload = mapOf(
                "contactUid" to contactUid?.take(128),
                "displayName" to cleanName,
                "username" to safeUsername.takeIf { it.isNotEmpty() },
                "phone" to phone.trim().take(40).takeIf { it.isNotEmpty() && !CallifyIdentityResolver.containsEmail(it) },
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>
            db.collection("users").document(uid).collection("contacts").document().set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "users/contacts")
            Result.failure(e)
        }
    }

    suspend fun deleteContact(contactId: String): Result<Unit> {
        return try {
            val uid = requireUserId()
            db.collection("users").document(uid).collection("contacts").document(contactId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "users/contacts/$contactId")
            Result.failure(e)
        }
    }

    fun observeBlocked(uid: String): Flow<List<BlockedEntry>> =
        db.collection("users").document(uid).collection("blocked")
            .snapshots()
            .map { it.toObjects(BlockedEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }

    suspend fun blockUser(blockedUid: String, displayName: String): Result<Unit> {
        return try {
            val uid = requireUserId()
            val docId = sanitizeId(blockedUid)
            db.collection("users").document(uid).collection("blocked").document(docId).set(
                mapOf(
                    "blockedUid" to docId,
                    "displayName" to displayName.trim().take(80).ifBlank { "User" },
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "users/blocked")
            Result.failure(e)
        }
    }

    suspend fun unblockUser(blockedUid: String): Result<Unit> {
        return try {
            val uid = requireUserId()
            db.collection("users").document(uid).collection("blocked").document(sanitizeId(blockedUid)).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "users/blocked/$blockedUid")
            Result.failure(e)
        }
    }

    // --- SMART QR CONNECT & FRIEND REQUESTS ---

    suspend fun syncQrTokenHash(rawToken: String): Result<Unit> {
        return try {
            val uid = requireUserId()
            val hash = com.example.util.QrCodeUtil.hashToken(rawToken)
            if (hash.length != 64) return Result.failure(IllegalArgumentException("Invalid QR token."))
            val dirRef = db.collection("directory").document(uid)
            val snap = dirRef.get().await()
            if (snap.exists() && snap.getString("qrTokenHash") != hash) {
                dirRef.update(
                    mapOf(
                        "qrTokenHash" to hash,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "directory/qrTokenHash")
            Result.failure(e)
        }
    }

    suspend fun getDirectoryEntryByUsername(username: String): DirectoryEntry? {
        if (CallifyIdentityResolver.looksLikeEmailQuery(username)) return null
        val clean = username.trim().removePrefix("@").lowercase()
        if (clean.length < 2 || clean.contains("@")) return null
        return try {
            val snap = db.collection("directory")
                .whereEqualTo("searchable", true)
                .whereEqualTo("username", clean)
                .limit(1)
                .get()
                .await()
            snap.documents.firstOrNull()
                ?.toObject(DirectoryEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?.let { CallifyIdentityResolver.sanitizePublicDirectoryEntry(it) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    fun observeFriendRequests(uid: String): Flow<List<FriendRequest>> =
        db.collection("friend_requests")
            .whereArrayContains("participantUids", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(FriendRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { (it.updatedAt ?: it.createdAt)?.seconds ?: Long.MAX_VALUE }
            }

    suspend fun sendFriendRequest(
        target: DirectoryEntry,
        senderProfile: UserProfile?,
        scannedToken: String = ""
    ): Result<String> {
        return try {
            val uid = requireUserId()
            val targetUid = target.userId.trim()
            if (targetUid.isBlank()) return Result.failure(IllegalArgumentException("Target user not found."))
            if (uid == targetUid) return Result.failure(IllegalArgumentException("You cannot send a friend request to yourself."))

            val freshTarget = getDirectoryEntry(targetUid) ?: target
            val isBlockedBySender = runCatching {
                db.collection("users").document(uid).collection("blocked").document(sanitizeId(targetUid)).get().await().exists()
            }.getOrDefault(false)

            val requestId = FriendRequestPolicy.deterministicId(uid, targetUid)
            val docRef = db.collection("friend_requests").document(requestId)
            val existingSnap = runCatching { docRef.get().await() }.getOrNull()
            val existingStatus = existingSnap?.takeIf { it.exists() }?.getString("status")

            val validationError = FriendRequestPolicy.validateSend(
                senderUid = uid,
                targetUid = targetUid,
                targetQrTokenHash = freshTarget.qrTokenHash,
                scannedToken = scannedToken,
                existingStatus = existingStatus,
                isBlockedBySender = isBlockedBySender,
                isBlockedByTarget = false // enforced authoritatively by Firestore security rules
            )
            if (validationError != null) {
                return Result.failure(IllegalStateException(validationError))
            }

            val tokenMatched = scannedToken.isNotBlank() &&
                freshTarget.qrTokenHash.length == 64 &&
                com.example.util.QrCodeUtil.verifyTokenAgainstHash(scannedToken, freshTarget.qrTokenHash)

            val fromName = (senderProfile?.displayName?.ifBlank { auth.currentUser?.displayName.orEmpty() }
                ?: auth.currentUser?.displayName.orEmpty())
                .trim().take(80).ifBlank { "Callify User" }
            val fromUsername = senderProfile?.username.orEmpty().trim().take(40)
            val fromPhoto = senderProfile?.photoUrl?.ifBlank { auth.currentUser?.photoUrl?.toString().orEmpty() }.orEmpty().take(90000)
            val toName = freshTarget.displayName.trim().take(80).ifBlank { "Callify User" }
            val toUsername = freshTarget.username.trim().take(40)
            val sortedParticipants = listOf(uid, targetUid).sorted()

            if (existingSnap == null || !existingSnap.exists()) {
                val payload = mapOf(
                    "requestId" to requestId,
                    "fromUid" to uid,
                    "fromName" to fromName,
                    "fromUsername" to fromUsername,
                    "fromPhotoUrl" to fromPhoto,
                    "toUid" to targetUid,
                    "toName" to toName,
                    "toUsername" to toUsername,
                    "participantUids" to sortedParticipants,
                    "status" to "pending",
                    "qrVerified" to tokenMatched,
                    "qrTokenHash" to if (tokenMatched) freshTarget.qrTokenHash else "",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            } else {
                val updates = mapOf(
                    "requestId" to requestId,
                    "fromUid" to uid,
                    "fromName" to fromName,
                    "fromUsername" to fromUsername,
                    "fromPhotoUrl" to fromPhoto,
                    "toUid" to targetUid,
                    "toName" to toName,
                    "toUsername" to toUsername,
                    "status" to "pending",
                    "qrVerified" to tokenMatched,
                    "qrTokenHash" to if (tokenMatched) freshTarget.qrTokenHash else "",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.update(updates).await()
            }
            Result.success(requestId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "friend_requests")
            val msg = if (e.message?.contains("PERMISSION_DENIED", ignoreCase = true) == true) {
                "Could not send request. This user may have blocked you or the QR expired."
            } else {
                e.localizedMessage ?: "Failed to send friend request."
            }
            Result.failure(IllegalStateException(msg, e))
        }
    }

    suspend fun respondToFriendRequest(request: FriendRequest, accept: Boolean): Result<Unit> {
        return try {
            val uid = requireUserId()
            if (request.toUid != uid) {
                return Result.failure(IllegalStateException("Only the recipient can respond to this request."))
            }
            val docId = request.requestId.ifBlank { request.id }
            val newStatus = if (accept) "accepted" else "rejected"
            db.collection("friend_requests").document(docId).update(
                mapOf(
                    "status" to newStatus,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            if (accept && request.fromUid.isNotBlank()) {
                runCatching {
                    val existingContacts = db.collection("users").document(uid).collection("contacts")
                        .whereEqualTo("contactUid", request.fromUid)
                        .limit(1)
                        .get()
                        .await()
                    if (existingContacts.isEmpty) {
                        addContact(
                            displayName = request.fromName.ifBlank { "@${request.fromUsername}" },
                            username = request.fromUsername,
                            phone = "",
                            contactUid = request.fromUid
                        )
                    }
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "friend_requests/${request.id}")
            Result.failure(e)
        }
    }

    suspend fun cancelFriendRequest(requestId: String): Result<Unit> {
        return try {
            requireUserId()
            db.collection("friend_requests").document(requestId).update(
                mapOf(
                    "status" to "cancelled",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "friend_requests/$requestId")
            Result.failure(e)
        }
    }


    suspend fun submitReport(targetUid: String, targetType: String, reason: String, details: String): Result<Unit> {
        return try {
            val uid = requireUserId()
            val cleanReason = reason.trim().take(120)
            if (cleanReason.length < 2) return Result.failure(IllegalArgumentException("Reason is required."))
            db.collection("reports").document().set(
                mapOf(
                    "reporterId" to uid,
                    "targetUid" to targetUid.take(128).ifBlank { "platform" },
                    "targetType" to targetType,
                    "reason" to cleanReason,
                    "details" to details.trim().take(600),
                    "status" to "open",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "reports")
            Result.failure(e)
        }
    }

    // --- MAIN MENU, CHAT MANAGEMENT & ACCOUNT ACTIONS ---

    suspend fun clearChatMessages(chat: Chat, uid: String): Result<Int> = try {
        requireUserId()
        val snap = db.collection("chats").document(chat.id).collection("messages")
            .whereArrayContains("memberUids", uid)
            .get().await()
        var cleared = 0
        for (doc in snap.documents) {
            val senderId = doc.getString("senderId") ?: ""
            if (senderId == uid) {
                try {
                    doc.reference.delete().await()
                    cleared++
                } catch (_: Exception) {
                    // Fallback to soft-clear if delete is disallowed
                    try {
                        doc.reference.update(
                            mapOf(
                                "text" to "Message cleared",
                                "deleted" to true,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                        cleared++
                    } catch (_: Exception) { }
                }
            }
        }
        db.collection("chats").document(chat.id).update(
            mapOf(
                "lastMessageText" to "Chat cleared",
                "lastMessageSenderId" to uid,
                "lastMessageAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(cleared)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.DELETE, "chats/${chat.id}/messages")
        Result.failure(e)
    }

    suspend fun deleteChat(chat: Chat, uid: String): Result<Boolean> = try {
        requireUserId()
        val canHardDelete = chat.createdBy == uid || CallifyConstants.isSuperAdminUser(auth.currentUser)
        if (canHardDelete) {
            db.collection("chats").document(chat.id).delete().await()
            Result.success(true)
        } else {
            val updatedArchived = (chat.archivedBy + uid).distinct()
            db.collection("chats").document(chat.id).update(
                mapOf(
                    "archivedBy" to updatedArchived,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(false)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.DELETE, "chats/${chat.id}")
        Result.failure(e)
    }

    suspend fun deleteStatus(statusId: String): Result<Unit> = try {
        requireUserId()
        db.collection("statuses").document(statusId).delete().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.DELETE, "statuses/$statusId")
        Result.failure(e)
    }

    suspend fun markAllChatsRead(chats: List<Chat>, uid: String): Result<Int> = try {
        requireUserId()
        var marked = 0
        for (chat in chats.take(25)) {
            val snap = db.collection("chats").document(chat.id).collection("messages")
                .whereArrayContains("memberUids", uid)
                .get().await()
            for (doc in snap.documents) {
                @Suppress("UNCHECKED_CAST")
                val readBy = (doc.get("readBy") as? List<String>).orEmpty()
                if (uid !in readBy) {
                    val updated = (readBy + uid).distinct().take(50)
                    doc.reference.update(
                        mapOf(
                            "readBy" to updated,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                    marked++
                }
            }
        }
        Result.success(marked)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "chats/readAll")
        Result.failure(e)
    }

    suspend fun getStarredMessages(chats: List<Chat>, uid: String): List<Message> {
        val result = mutableListOf<Message>()
        for (chat in chats.take(25)) {
            try {
                val snap = db.collection("chats").document(chat.id).collection("messages")
                    .whereArrayContains("memberUids", uid)
                    .get().await()
                val msgs = snap.toObjects(Message::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                result.addAll(msgs.filter { uid in it.starredBy })
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) { }
        }
        return result.sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
    }

    suspend fun getAllEvents(chats: List<Chat>, uid: String): List<Message> {
        val result = mutableListOf<Message>()
        for (chat in chats.take(25)) {
            try {
                val snap = db.collection("chats").document(chat.id).collection("messages")
                    .whereArrayContains("memberUids", uid)
                    .get().await()
                val msgs = snap.toObjects(Message::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                result.addAll(msgs.filter { it.messageType == "event" })
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) { }
        }
        return result.sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
    }

    suspend fun broadcastMessage(targetChats: List<Chat>, senderName: String, text: String): Result<Int> = try {
        requireUserId()
        val clean = text.trim()
        if (clean.isBlank()) return Result.failure(IllegalArgumentException("Broadcast message cannot be empty."))
        var sentCount = 0
        for (chat in targetChats) {
            val res = sendMessage(chat = chat, senderName = senderName, text = clean, forwarded = false)
            if (res.isSuccess) sentCount++
        }
        Result.success(sentCount)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun recordBackup(): Result<Unit> =
        updatePreferences(mapOf("lastBackupAt" to FieldValue.serverTimestamp()))

    suspend fun deleteOwnAccount(uid: String): Result<Unit> = try {
        // Hide user from discovery directory before removing Auth account
        try {
            db.collection("directory").document(uid).update(
                mapOf(
                    "searchable" to false,
                    "presence" to "offline",
                    "lastSeenAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (_: Exception) { }
        val user = auth.currentUser
            ?: return Result.failure(IllegalStateException("No active signed-in session."))
        user.delete().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException) {
        Result.failure(IllegalStateException("Please sign out and log in again with Phone OTP before deleting your account."))
    } catch (e: Exception) {
        Result.failure(e)
    }
}

