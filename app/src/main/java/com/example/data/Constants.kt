package com.example.data

object CallifyConstants {
    // Trusted Super Admin verified claims checked server-side in Firestore security rules
    const val SUPER_ADMIN_PHONE = "+8801991718722"
    const val SUPER_ADMIN_EMAIL = "pmd21285@gmail.com"

    fun isSuperAdminPhone(phone: String?): Boolean =
        !phone.isNullOrBlank() && phone.trim() == SUPER_ADMIN_PHONE

    fun isSuperAdminClaims(
        isAnonymous: Boolean,
        phoneNumber: String?,
        email: String?,
        isEmailVerified: Boolean
    ): Boolean {
        if (isAnonymous) return false
        if (isSuperAdminPhone(phoneNumber)) return true
        return isEmailVerified && email?.trim().equals(SUPER_ADMIN_EMAIL, ignoreCase = true)
    }

    fun isSuperAdminUser(user: com.google.firebase.auth.FirebaseUser?): Boolean {
        if (user == null) return false
        return isSuperAdminClaims(
            isAnonymous = user.isAnonymous,
            phoneNumber = user.phoneNumber,
            email = user.email,
            isEmailVerified = user.isEmailVerified
        )
    }

    const val APP_NAME = "Callify"
    const val GLOBAL_SETTINGS_ID = "global"

    // Master switch for Ads — completely OFF until user explicitly requests enabling
    const val ADS_ENABLED = false

    val REACTION_EMOJIS = listOf("👍", "❤️", "😂", "😮", "🙏", "🔥")
    val STORY_REACTIONS = listOf("😍", "😢", "👍", "🔥", "😂", "❤️")

    val STATUS_BG_PRESETS = listOf(
        "#008069",
        "#065F46",
        "#0F172A",
        "#1D4ED8",
        "#7C2D12",
        "#831843",
        "#1A1A1A"
    )

    val WALLPAPER_PRESETS = listOf(
        "default" to "Callify Emerald",
        "obsidian" to "Obsidian Dark",
        "ocean" to "Midnight Ocean",
        "warm" to "Crimson Ember",
        "slate" to "Arctic Slate",
        "violet" to "Deep Amethyst"
    )

    val APP_THEMES = listOf(
        "emerald" to "Callify Emerald",
        "gold" to "Yellow & Red",
        "crimson" to "Red & Yellow"
    )

    val THEME_MODES = listOf(
        "system" to "System Default",
        "dark" to "Dark Theme",
        "light" to "Light Theme"
    )

    val CHAT_THEMES = listOf(
        "emerald" to "Callify Emerald",
        "gold" to "Callify Gold",
        "red" to "Callify Red",
        "graphite" to "Dark Graphite"
    )

    val FONT_SIZES = listOf(
        "small" to "Small",
        "normal" to "Normal",
        "large" to "Large"
    )

    val PRIVACY_OPTIONS = listOf(
        "everyone" to "Everyone",
        "contacts" to "My Contacts",
        "nobody" to "Nobody"
    )

    val RINGTONE_PRESETS = listOf(
        "Callify Pulse",
        "Classic Ring",
        "Soft Chime",
        "Vibrate Only",
        "Silent"
    )

    val OFFICIAL_UPDATE_CATEGORIES = listOf(
        "Upcoming Features",
        "Tomorrow's Update",
        "New Feature Released",
        "Bug Fix Update",
        "Maintenance Notice",
        "Important Announcement"
    )

    val EMOJI_CATEGORIES: List<Pair<String, List<String>>> = listOf(
        "😊" to listOf(
            "😀", "😃", "😄", "😁", "😆", "😅", "🤣", "😂",
            "🙂", "🙃", "😉", "😊", "😇", "🥰", "😍", "🤩",
            "😘", "😗", "😚", "😋", "😛", "😜", "🤪", "😝",
            "🤑", "🤗", "🤭", "🤫", "🤔", "🤐", "🤨", "😐",
            "😑", "😶", "😏", "😒", "🙄", "😬", "😌", "😔",
            "😪", "😴", "😷", "🤒", "🤕", "🤢", "🤮", "🥵",
            "🥶", "🥴", "😵", "🤯", "🤠", "🥳", "😎", "🤓",
            "😕", "😟", "🙁", "😮", "😯", "😲", "😳", "🥺",
            "😦", "😧", "😨", "😰", "😥", "😢", "😭", "😱",
            "😖", "😣", "😞", "😓", "😩", "😫", "😤", "😡"
        ),
        "👍" to listOf(
            "👋", "🤚", "🖐️", "✋", "🖖", "👌", "🤏", "✌️",
            "🤞", "🤟", "🤘", "🤙", "👈", "👉", "👆", "👇",
            "☝️", "👍", "👎", "✊", "👊", "🤛", "🤜", "👏",
            "🙌", "👐", "🤲", "🤝", "🙏", "✍️", "💪", "🦾",
            "🫶", "❤️‍🔥", "👀", "👁️", "👅", "👄", "💋", "🧠"
        ),
        "❤️" to listOf(
            "❤️", "🧡", "💛", "💚", "💙", "💜", "🖤", "🤍",
            "🤎", "💔", "❣️", "💕", "💞", "💓", "💗", "💖",
            "💘", "💝", "💟", "☮️", "✨", "⭐", "🌟", "💫",
            "🔥", "💯", "💥", "💢", "💦", "💨", "🕳️", "💬"
        ),
        "🎉" to listOf(
            "🎉", "🎊", "🎈", "🎁", "🎂", "🍰", "🧁", "🥂",
            "🍾", "🎆", "🎇", "🏆", "🥇", "🥈", "🥉", "🏅",
            "🎯", "🎮", "🎵", "🎶", "🎤", "🎧", "🎬", "📸",
            "🚀", "✈️", "🚗", "🏡", "🌹", "🌸", "🌺", "🌻"
        )
    )
}
