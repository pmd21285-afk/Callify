package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.DirectoryEntry

/**
 * Strips non-digits so phone numbers match cleanly across "+880...", "017...", spaces, and dashes.
 */
fun normalizePhoneDigits(raw: String): String = raw.filter { it.isDigit() }.take(24)

/**
 * Returns true if the query looks like a phone number (enough digits to avoid noisy partial matches).
 */
fun looksLikePhoneQuery(query: String): Boolean = normalizePhoneDigits(query).length >= 5

/**
 * Matches a Callify DirectoryEntry by display name, @username/ID, or phone number (with smart
 * Bangladesh/international leading-0 / country-code normalization).
 */
fun matchesDirectoryByNumberOrId(entry: DirectoryEntry, rawQuery: String): Boolean {
    return com.example.data.ChatSearchFilter.matchesDirectoryEntryPrivate(entry, rawQuery)
}

/**
 * Privacy-safe lookup result card showing a registered Callify account's avatar,
 * sanitized name, Username (@handle), optional non-email phone number, sanitized bio preview,
 * and 1-tap Chat/Audio/Video/Save actions. Never displays any email or Gmail address.
 */
@Composable
fun DirectoryLookupCard(
    entry: DirectoryEntry,
    isBn: Boolean,
    modifier: Modifier = Modifier,
    onChat: (() -> Unit)? = null,
    onAudioCall: (() -> Unit)? = null,
    onVideoCall: (() -> Unit)? = null,
    onSave: (() -> Unit)? = null,
    onCardClick: (() -> Unit)? = null
) {
    val safeEntry = com.example.data.CallifyIdentityResolver.sanitizePublicDirectoryEntry(entry)
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
        ),
        modifier = modifier
            .fillMaxWidth()
            .let { if (onCardClick != null) it.clickable(onClick = onCardClick) else it }
            .testTag("directory_lookup_card_${safeEntry.userId}")
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                UserAvatar(
                    name = safeEntry.displayName,
                    photoUrl = safeEntry.photoUrl,
                    size = 48.dp,
                    online = safeEntry.presence == "online"
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = safeEntry.displayName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Spacer(Modifier.width(6.dp))
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Icon(
                                    Icons.Default.Verified,
                                    contentDescription = "Callify ID",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(12.dp)
                                )
                                Spacer(Modifier.width(3.dp))
                                Text(
                                    text = "Callify",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = buildString {
                            append("Username: @${safeEntry.username}")
                            if (safeEntry.phone.isNotBlank()) {
                                append(" • ${safeEntry.phone}")
                            }
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("directory_lookup_username_${safeEntry.userId}")
                    )
                    if (safeEntry.bio.isNotBlank()) {
                        Text(
                            text = safeEntry.bio,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (onChat != null || onAudioCall != null || onVideoCall != null || onSave != null) {
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            MaterialTheme.colorScheme.surface.copy(alpha = 0.45f),
                            RoundedCornerShape(12.dp)
                        )
                        .padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (onChat != null) {
                        IconButton(
                            onClick = onChat,
                            modifier = Modifier.testTag("lookup_chat_${entry.userId}")
                        ) {
                            Icon(
                                Icons.Default.ChatBubble,
                                contentDescription = if (isBn) "মেসেজ করুন" else "Chat",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    if (onAudioCall != null) {
                        IconButton(
                            onClick = onAudioCall,
                            modifier = Modifier.testTag("lookup_audio_${entry.userId}")
                        ) {
                            Icon(
                                Icons.Default.Call,
                                contentDescription = if (isBn) "অডিও কল" else "Audio call",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    if (onVideoCall != null) {
                        IconButton(
                            onClick = onVideoCall,
                            modifier = Modifier.testTag("lookup_video_${entry.userId}")
                        ) {
                            Icon(
                                Icons.Default.Videocam,
                                contentDescription = if (isBn) "ভিডিও কল" else "Video call",
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    if (onSave != null) {
                        IconButton(
                            onClick = onSave,
                            modifier = Modifier.testTag("lookup_save_${entry.userId}")
                        ) {
                            Icon(
                                Icons.Default.PersonAdd,
                                contentDescription = if (isBn) "সেভ করুন" else "Save number",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Shown when the user searches a phone number that is not yet registered on Callify,
 * offering WhatsApp-style quick Dial and Save actions.
 */
@Composable
fun NotOnCallifyNumberCard(
    phoneQuery: String,
    isBn: Boolean,
    onDial: (() -> Unit)? = null,
    onSave: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val displayPhone = phoneQuery.trim()
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
        ),
        modifier = modifier.fillMaxWidth().testTag("not_on_callify_card")
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            UserAvatar(name = "#", size = 44.dp)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = displayPhone,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (isBn) "এই নাম্বারটি এখনও Callify-তে নেই" else "Not on Callify yet",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (onDial != null) {
                IconButton(onClick = onDial, modifier = Modifier.testTag("not_on_callify_dial")) {
                    Icon(
                        Icons.Default.Call,
                        contentDescription = if (isBn) "কল করুন" else "Dial",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
            if (onSave != null) {
                IconButton(onClick = onSave, modifier = Modifier.testTag("not_on_callify_save")) {
                    Icon(
                        Icons.Default.PersonAdd,
                        contentDescription = if (isBn) "সেভ করুন" else "Save number",
                        tint = MaterialTheme.colorScheme.secondary
                    )
                }
            }
        }
    }
}
