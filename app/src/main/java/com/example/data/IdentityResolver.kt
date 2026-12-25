package com.example.data

/**
 * Single source of truth for resolving a user's display name, username, and avatar
 * strictly by Firebase UID while preventing personal email/Gmail addresses from
 * ever appearing in public search results, profile previews, or contact suggestions.
 */
object CallifyIdentityResolver {

    private val EMAIL_REGEX = Regex("[A-Za-z0-9._%+\\-]+@[A-Za-z0-9.\\-]+\\.[A-Za-z]{2,}")
    private val EMAIL_QUERY_REGEX = Regex("^\\S+@\\S+\\.\\S+$")

    fun containsEmail(value: String?): Boolean {
        if (value.isNullOrBlank()) return false
        return EMAIL_REGEX.containsMatchIn(value)
    }

    /**
     * Returns true when a search input appears to be an email/Gmail lookup attempt
     * (for example "rahim@gmail.com" or "@gmail.com").
     */
    fun looksLikeEmailQuery(rawQuery: String?): Boolean {
        val trimmed = rawQuery?.trim().orEmpty()
        if (trimmed.isEmpty()) return false
        if (containsEmail(trimmed)) return true
        if (EMAIL_QUERY_REGEX.matches(trimmed)) return true
        val lower = trimmed.lowercase()
        return lower.contains("@gmail") ||
            lower.contains("@yahoo") ||
            lower.contains("@outlook") ||
            lower.contains("@hotmail") ||
            lower.contains("@icloud") ||
            lower.contains("@proton")
    }

    fun stripEmailAddresses(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        return EMAIL_REGEX.replace(raw, "")
            .replace(Regex("\\s{2,}"), " ")
            .trim(' ', '•', '-', ',', ';', '|')
    }

    fun sanitizePublicText(raw: String?, fallback: String = ""): String {
        val cleaned = stripEmailAddresses(raw)
        return cleaned.ifBlank { fallback }
    }

    /**
     * Ensures a public username never exposes an email address.
     */
    fun sanitizePublicUsername(raw: String?, fallbackUid: String = ""): String {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty() || containsEmail(trimmed)) {
            return fallbackUid.takeIf { it.isNotBlank() }?.let { "user_${it.take(8).lowercase()}" }.orEmpty()
        }
        val withoutAt = trimmed.removePrefix("@")
        val normalized = normalizeUsername(withoutAt)
        return if (normalized.length >= 2) {
            normalized
        } else {
            fallbackUid.takeIf { it.isNotBlank() }?.let { "user_${it.take(8).lowercase()}" }.orEmpty()
        }
    }

    /**
     * Generates a privacy-safe default public username without ever reading or exposing
     * the user's Gmail/email prefix.
     */
    fun generatePrivacySafeUsername(displayName: String?, uid: String): String {
        val safeUidSuffix = uid.filter { it.isLetterOrDigit() }.lowercase().take(6).ifBlank { "member" }
        val cleanDisplay = sanitizePublicText(displayName)
            .takeIf { it.isNotBlank() && !it.equals("Callify User", ignoreCase = true) }
        val base = if (cleanDisplay != null) {
            normalizeUsername(cleanDisplay).take(20)
        } else {
            ""
        }
        val candidate = when {
            base.length >= 3 -> base
            else -> "user_$safeUidSuffix"
        }
        return if (isValidUsername(candidate)) candidate else "user_$safeUidSuffix"
    }

    /**
     * Sanitizes a [DirectoryEntry] so no email/Gmail address can leak through
     * displayName, username, bio, or phone, and so phone/phoneDigits are stripped
     * unless [DirectoryEntry.phonePublicConsent] is explicitly enabled by the user.
     */
    fun sanitizePublicDirectoryEntry(entry: DirectoryEntry): DirectoryEntry {
        val safeUsername = sanitizePublicUsername(entry.username, entry.userId)
        val safeName = sanitizePublicText(
            entry.displayName,
            fallback = if (safeUsername.isNotBlank()) "@$safeUsername" else "Callify User"
        )
        val safeBio = stripEmailAddresses(entry.bio)
        val allowPhone = entry.phonePublicConsent &&
            entry.phone.isNotBlank() &&
            !containsEmail(entry.phone)
        val safePhone = if (allowPhone) entry.phone.trim() else ""
        val safeDigits = if (allowPhone) {
            entry.phoneDigits.filter { it.isDigit() }.take(24)
                .ifBlank { safePhone.filter { it.isDigit() }.take(24) }
        } else {
            ""
        }
        return entry.copy(
            displayName = safeName,
            username = safeUsername,
            bio = safeBio,
            phone = safePhone,
            phoneDigits = safeDigits
        )
    }

    fun peerUidForDirectChat(chat: Chat, currentUserId: String): String? {
        if (chat.chatType.equals("group", ignoreCase = true)) return null
        val other = chat.memberUids.firstOrNull { it.isNotBlank() && it != currentUserId }
        return other ?: chat.memberUids.firstOrNull { it.isNotBlank() }
    }

    fun resolveChatDisplayName(
        chat: Chat,
        currentUserId: String,
        directoryByUid: Map<String, DirectoryEntry>
    ): String {
        if (chat.chatType.equals("group", ignoreCase = true)) {
            return sanitizePublicText(chat.title, "Group Chat")
        }
        val peerUid = peerUidForDirectChat(chat, currentUserId)
        if (peerUid == currentUserId && chat.memberUids.distinct().size == 1) {
            val selfEntry = directoryByUid[currentUserId]
            val raw = selfEntry?.displayName?.ifBlank { "Saved Messages (You)" }
                ?: chat.title.ifBlank { "Saved Messages (You)" }
            return sanitizePublicText(raw, "Saved Messages (You)")
        }
        val entry = peerUid?.let { directoryByUid[it] }
        val safeEntryName = entry?.displayName?.let { sanitizePublicText(it) }.orEmpty()
        val safeEntryUsername = entry?.username?.let { sanitizePublicUsername(it) }.orEmpty()
        return when {
            safeEntryName.isNotBlank() -> safeEntryName
            safeEntryUsername.isNotBlank() -> "@$safeEntryUsername"
            chat.title.isNotBlank() -> sanitizePublicText(chat.title, "Direct Chat")
            peerUid != null -> "User ${peerUid.take(6)}"
            else -> "Direct Chat"
        }
    }

    fun resolveChatAvatarUrl(
        chat: Chat,
        currentUserId: String,
        directoryByUid: Map<String, DirectoryEntry>
    ): String {
        if (chat.chatType.equals("group", ignoreCase = true)) return chat.avatarUrl
        val peerUid = peerUidForDirectChat(chat, currentUserId)
        val entry = peerUid?.let { directoryByUid[it] }
        if (entry != null && entry.photoUrl.isNotBlank()) return entry.photoUrl
        // Only fall back to chat.avatarUrl if it isn't a truncated/corrupted data URL
        return if (isLikelyValidPhotoRef(chat.avatarUrl)) chat.avatarUrl else ""
    }

    fun resolveCallPeerUid(call: CallRecord, currentUserId: String): String? {
        return if (call.callerId == currentUserId) {
            call.calleeIds.firstOrNull { it.isNotBlank() && it != currentUserId }
                ?: call.participantUids.firstOrNull { it.isNotBlank() && it != currentUserId }
        } else {
            call.callerId.takeIf { it.isNotBlank() }
        }
    }

    fun resolveCallDisplayName(
        call: CallRecord,
        currentUserId: String,
        directoryByUid: Map<String, DirectoryEntry>
    ): String {
        val peerUid = resolveCallPeerUid(call, currentUserId)
        val entry = peerUid?.let { directoryByUid[it] }
        val safeEntryName = entry?.displayName?.let { sanitizePublicText(it) }.orEmpty()
        val safeEntryUsername = entry?.username?.let { sanitizePublicUsername(it) }.orEmpty()
        if (safeEntryName.isNotBlank()) return safeEntryName
        if (safeEntryUsername.isNotBlank()) return "@$safeEntryUsername"
        val isOutgoing = call.callerId == currentUserId
        return if (isOutgoing) {
            peerUid?.let { "User ${it.take(6)}" } ?: "Callify Call"
        } else {
            sanitizePublicText(call.callerName, "Incoming Call")
        }
    }

    fun resolveCallAvatarUrl(
        call: CallRecord,
        currentUserId: String,
        directoryByUid: Map<String, DirectoryEntry>
    ): String {
        val peerUid = resolveCallPeerUid(call, currentUserId)
        return peerUid?.let { directoryByUid[it]?.photoUrl }.orEmpty()
    }

    fun resolveStoryOwnerName(
        status: StatusUpdate,
        directoryByUid: Map<String, DirectoryEntry>
    ): String {
        if (status.isOfficial) return "Callify Official"
        val entry = directoryByUid[status.ownerId]
        val safeEntryName = entry?.displayName?.let { sanitizePublicText(it) }.orEmpty()
        val safeEntryUsername = entry?.username?.let { sanitizePublicUsername(it) }.orEmpty()
        return when {
            safeEntryName.isNotBlank() -> safeEntryName
            safeEntryUsername.isNotBlank() -> "@$safeEntryUsername"
            status.ownerName.isNotBlank() -> sanitizePublicText(status.ownerName, "Callify User")
            else -> "Callify User"
        }
    }

    fun resolveStoryOwnerAvatar(
        status: StatusUpdate,
        directoryByUid: Map<String, DirectoryEntry>
    ): String {
        if (status.isOfficial) return ""
        val entry = directoryByUid[status.ownerId]
        if (entry != null && entry.photoUrl.isNotBlank()) return entry.photoUrl
        return if (isLikelyValidPhotoRef(status.ownerAvatarUrl)) status.ownerAvatarUrl else ""
    }

    fun normalizeUsername(raw: String): String =
        raw.trim().removePrefix("@").lowercase()
            .replace(Regex("[^a-z0-9_.-]"), "_")
            .replace(Regex("_+"), "_")
            .trim('_', '.', '-')
            .take(32)

    fun isValidUsername(username: String): Boolean =
        Regex("^[a-z0-9][a-z0-9_.-]{2,31}$").matches(username)

    /**
     * Guards against displaying corrupted/truncated base64 data URLs
     * (e.g., old chat documents truncated at 580 characters).
     */
    fun isLikelyValidPhotoRef(value: String?): Boolean {
        if (value.isNullOrBlank()) return false
        return if (value.startsWith("data:image/")) {
            val comma = value.indexOf(',')
            comma > 0 && value.length > 600
        } else {
            value.startsWith("https://") ||
                value.startsWith("http://") ||
                value.startsWith("content://") ||
                value.startsWith("file://")
        }
    }
}
