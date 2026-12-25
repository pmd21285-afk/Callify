package com.example.data

import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class CallifyAdminRepository(private val db: FirebaseFirestore) {

    private val auth = Firebase.auth

    private fun requireUid(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Authentication required.")

    private fun isSuperAdmin(): Boolean =
        CallifyConstants.isSuperAdminUser(auth.currentUser)

    fun observeAllUsers(): Flow<List<UserProfile>> =
        db.collection("users").snapshots().map {
            it.toObjects(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        }

    fun observeAllChats(): Flow<List<Chat>> =
        db.collection("chats").snapshots().map {
            it.toObjects(Chat::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        }

    fun observeAllCommunities(): Flow<List<Community>> =
        db.collection("communities").snapshots().map {
            it.toObjects(Community::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        }

    fun observeAllCalls(): Flow<List<CallRecord>> =
        db.collection("calls").snapshots().map {
            it.toObjects(CallRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        }

    fun observeAllReports(): Flow<List<Report>> =
        db.collection("reports").snapshots().map {
            it.toObjects(Report::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        }

    fun observeAdmins(): Flow<List<AdminRecord>> =
        db.collection("admins").snapshots().map {
            it.toObjects(AdminRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        }

    fun observeAuditLogs(): Flow<List<AuditLog>> =
        db.collection("audit_logs").snapshots().map { snap ->
            snap.toObjects(AuditLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .sortedByDescending { it.createdAt?.seconds ?: 0L }
        }

    private suspend fun writeAuditLog(action: String, targetId: String, summary: String) {
        val actor = requireUid()
        db.collection("audit_logs").document().set(
            mapOf(
                "actorUid" to actor,
                "action" to action.take(80),
                "targetId" to targetId.take(128).ifBlank { "global" },
                "summary" to summary.take(300),
                "createdAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    suspend fun setUserModeration(targetUid: String, suspended: Boolean, banned: Boolean): Result<Unit> =
        try {
            val actorUid = requireUid()
            if (targetUid == actorUid) {
                return Result.failure(IllegalArgumentException("You cannot suspend or ban your own account."))
            }
            if (!isSuperAdmin()) {
                val targetIsAdmin = runCatching {
                    db.collection("admins").document(targetUid).get().await().exists()
                }.getOrDefault(false)
                if (targetIsAdmin) {
                    return Result.failure(IllegalStateException("Only Super Admin can moderate another Admin."))
                }
            }
            db.collection("users").document(targetUid).update(
                mapOf(
                    "suspended" to suspended,
                    "banned" to banned,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            writeAuditLog(
                action = if (banned) "ban_user" else if (suspended) "suspend_user" else "restore_user",
                targetId = targetUid,
                summary = "Updated moderation flags: suspended=$suspended, banned=$banned"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$targetUid")
            Result.failure(e)
        }

    suspend fun appointAdmin(adminUid: String, roleLabel: String): Result<Unit> =
        try {
            val uid = requireUid()
            check(isSuperAdmin()) { "Only Super Admin can appoint admins." }
            val cleanUid = adminUid.trim().replace(Regex("[^a-zA-Z0-9_\\-]"), "")
            if (cleanUid.length < 6) return Result.failure(IllegalArgumentException("Enter a valid Firebase UID."))
            db.collection("admins").document(cleanUid).set(
                mapOf(
                    "adminUid" to cleanUid,
                    "grantedBy" to uid,
                    "roleLabel" to roleLabel.trim().take(40).ifBlank { "Admin" },
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            writeAuditLog("appoint_admin", cleanUid, "Appointed $roleLabel")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "admins/$adminUid")
            Result.failure(e)
        }

    suspend fun removeAdmin(adminUid: String): Result<Unit> =
        try {
            requireUid()
            check(isSuperAdmin()) { "Only Super Admin can remove admins." }
            db.collection("admins").document(adminUid).delete().await()
            writeAuditLog("remove_admin", adminUid, "Removed admin role")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "admins/$adminUid")
            Result.failure(e)
        }

    suspend fun updateReportStatus(reportId: String, status: String): Result<Unit> =
        try {
            requireUid()
            db.collection("reports").document(reportId).update(
                mapOf(
                    "status" to status,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            writeAuditLog("update_report", reportId, "Report marked as $status")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "reports/$reportId")
            Result.failure(e)
        }

    suspend fun savePlatformSettings(
        announcement: String,
        maintenanceMode: Boolean,
        allowNewGroups: Boolean,
        allowPublicChannels: Boolean,
        maxUploadMb: Long
    ): Result<Unit> =
        try {
            val uid = requireUid()
            check(isSuperAdmin()) { "Only Super Admin can modify platform settings." }
            val ref = db.collection("platform_settings").document(CallifyConstants.GLOBAL_SETTINGS_ID)
            val snap = ref.get().await()
            if (snap.exists()) {
                ref.update(
                    mapOf(
                        "announcement" to announcement.trim().take(500),
                        "maintenanceMode" to maintenanceMode,
                        "allowNewGroups" to allowNewGroups,
                        "allowPublicChannels" to allowPublicChannels,
                        "maxUploadMb" to maxUploadMb.coerceIn(1L, 500L),
                        "updatedBy" to uid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                ref.set(
                    mapOf(
                        "announcement" to announcement.trim().take(500),
                        "maintenanceMode" to maintenanceMode,
                        "allowNewGroups" to allowNewGroups,
                        "allowPublicChannels" to allowPublicChannels,
                        "maxUploadMb" to maxUploadMb.coerceIn(1L, 500L),
                        "updatedBy" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            writeAuditLog("update_settings", "global", "Updated platform configuration")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "platform_settings/global")
            Result.failure(e)
        }

    suspend fun publishOfficialStatus(
        content: String,
        bgHex: String,
        officialCategory: String,
        statusType: String = "text",
        caption: String = "",
        mediaDataUrl: String = ""
    ): Result<String> = try {
        val uid = requireUid()
        check(isSuperAdmin()) { "Only Super Admin can publish official updates." }
        val cleanType = if (statusType in listOf("text", "photo", "video")) statusType else "text"
        val cleanContent = content.trim().take(500).ifBlank {
            when (cleanType) {
                "photo" -> "Official Callify Photo Update"
                "video" -> "Official Callify Video Update"
                else -> return Result.failure(IllegalArgumentException("Update message cannot be empty."))
            }
        }
        val cleanCaption = caption.trim().take(500)
        val cleanCategory = officialCategory.trim().take(60)
        val ref = db.collection("statuses").document()
        // Keep official updates active for 7 days so every user sees them on their Chats Dashboard
        val expiresAt = com.google.firebase.Timestamp(
            com.google.firebase.Timestamp.now().seconds + 7L * 24L * 3600L,
            0
        )
        val payload = mutableMapOf<String, Any>(
            "ownerId" to uid,
            "ownerName" to "Callify Official",
            "ownerAvatarUrl" to "",
            "statusType" to cleanType,
            "content" to cleanContent,
            "caption" to cleanCaption,
            "isOfficial" to true,
            "officialCategory" to cleanCategory,
            "bgHex" to bgHex.ifBlank { "#0B3B2E" },
            "privacy" to "everyone",
            "viewerUids" to emptyList<String>(),
            "reactedBy" to emptyList<String>(),
            "reactionCount" to 0L,
            "expiresAt" to expiresAt,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (mediaDataUrl.isNotBlank() && mediaDataUrl.length <= 260_000) {
            payload["mediaDataUrl"] = mediaDataUrl
        }
        ref.set(payload).await()
        writeAuditLog("publish_official_status", ref.id, "Published official $cleanType update ($cleanCategory)")
        Result.success(ref.id)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "statuses")
        Result.failure(e)
    }
}
