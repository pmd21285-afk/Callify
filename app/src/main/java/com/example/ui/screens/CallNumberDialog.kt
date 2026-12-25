package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.DirectoryEntry
import com.example.ui.components.UserAvatar
import com.example.ui.components.looksLikePhoneQuery
import com.example.ui.components.matchesDirectoryByNumberOrId

private data class DialCountry(val flag: String, val name: String, val code: String)

private val DIAL_COUNTRIES = listOf(
    DialCountry("🇧🇩", "Bangladesh", "+880"),
    DialCountry("🇮🇳", "India", "+91"),
    DialCountry("🇵🇰", "Pakistan", "+92"),
    DialCountry("🇸🇦", "Saudi Arabia", "+966"),
    DialCountry("🇦🇪", "UAE", "+971"),
    DialCountry("🇲🇾", "Malaysia", "+60"),
    DialCountry("🇬🇧", "UK", "+44"),
    DialCountry("🇺🇸", "USA", "+1"),
    DialCountry("🌍", "Other", "")
)

private fun launchExternalDialer(context: Context, phone: String) {
    val cleaned = phone.filter { it.isDigit() || it == '+' }
    if (cleaned.length < 4) {
        Toast.makeText(context, "Enter a valid phone number", Toast.LENGTH_SHORT).show()
        return
    }
    try {
        context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$cleaned")))
    } catch (_: Exception) {
        Toast.makeText(context, "No dialer app available", Toast.LENGTH_SHORT).show()
    }
}

private fun shareCallifyInvite(context: Context, phone: String, isBn: Boolean) {
    val message = if (isBn) {
        "হ্যালো! ফ্রি অডিও ও ভিডিও কলের জন্য Callify অ্যাপে যুক্ত হোন ($phone)।"
    } else {
        "Hey! Join me on Callify for free chat, audio & video calls ($phone)."
    }
    try {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, message)
        }
        context.startActivity(Intent.createChooser(sendIntent, if (isBn) "ইনভাইট পাঠান" else "Invite to Callify"))
    } catch (_: Exception) {
        Toast.makeText(context, "Unable to open share sheet", Toast.LENGTH_SHORT).show()
    }
}

/**
 * WhatsApp-style "Call a number" dialog with country code picker, numeric dialpad,
 * real-time Callify ID lookup, 1-tap Audio/Video/Chat for Callify users, and
 * System Dialer + Save + Invite actions for numbers not yet on Callify.
 */
@Composable
fun CallNumberDialog(
    isBn: Boolean,
    peers: List<DirectoryEntry>,
    onDismiss: () -> Unit,
    onStartCall: (calleeIds: List<String>, callType: String) -> Unit,
    onStartChat: (DirectoryEntry) -> Unit,
    onSaveNumber: (name: String, username: String, phone: String, contactUid: String?) -> Unit
) {
    val context = LocalContext.current
    var mode by remember { mutableStateOf("dialpad") } // "dialpad" or "accounts"
    var selectedCountry by remember { mutableStateOf(DIAL_COUNTRIES.first()) }
    var showCountryMenu by remember { mutableStateOf(false) }
    var rawNumber by remember { mutableStateOf("") }

    val fullNumber = remember(selectedCountry, rawNumber) {
        val trimmed = rawNumber.trim()
        when {
            trimmed.isEmpty() -> selectedCountry.code
            trimmed.startsWith("+") -> trimmed
            selectedCountry.code.isNotEmpty() -> {
                val localPart = if (selectedCountry.code == "+880") trimmed.trimStart('0') else trimmed
                "${selectedCountry.code}$localPart"
            }
            else -> trimmed
        }
    }

    val matchedPeer = remember(peers, rawNumber, fullNumber) {
        if (rawNumber.length >= 4 && looksLikePhoneQuery(rawNumber)) {
            peers.firstOrNull {
                matchesDirectoryByNumberOrId(it, rawNumber) || matchesDirectoryByNumberOrId(it, fullNumber)
            }
        } else null
    }

    val hasValidNumber = rawNumber.filter { it.isDigit() }.length >= 5

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Dialpad, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(if (isBn) "নতুন নাম্বারে কল" else "Call a Number", maxLines = 1)
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = mode == "dialpad",
                        onClick = { mode = "dialpad" },
                        label = { Text(if (isBn) "ডায়ালপ্যাড" else "Dialpad") },
                        modifier = Modifier.testTag("dialer_mode_pad")
                    )
                    FilterChip(
                        selected = mode == "accounts",
                        onClick = { mode = "accounts" },
                        label = { Text(if (isBn) "একাউন্ট (${peers.size})" else "Accounts (${peers.size})") },
                        modifier = Modifier.testTag("dialer_mode_accounts")
                    )
                }

                if (mode == "dialpad") {
                    // Country selector + live number display
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            Box {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f),
                                    modifier = Modifier.clickable { showCountryMenu = true }.testTag("dialer_country_picker")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp)
                                    ) {
                                        Text("${selectedCountry.flag} ${selectedCountry.code.ifBlank { "+" }}", style = MaterialTheme.typography.labelLarge)
                                        Icon(Icons.Default.ArrowDropDown, contentDescription = "Select country", modifier = Modifier.size(18.dp))
                                    }
                                }
                                DropdownMenu(
                                    expanded = showCountryMenu,
                                    onDismissRequest = { showCountryMenu = false }
                                ) {
                                    DIAL_COUNTRIES.forEach { c ->
                                        DropdownMenuItem(
                                            text = { Text("${c.flag} ${c.name} ${c.code}") },
                                            onClick = {
                                                selectedCountry = c
                                                showCountryMenu = false
                                            }
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = rawNumber.ifBlank { if (isBn) "নাম্বার লিখুন…" else "Enter number…" },
                                style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp),
                                color = if (rawNumber.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f).testTag("dialer_number_display")
                            )
                            if (rawNumber.isNotEmpty()) {
                                IconButton(
                                    onClick = { rawNumber = rawNumber.dropLast(1) },
                                    modifier = Modifier.testTag("dialer_backspace")
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.Backspace,
                                        contentDescription = if (isBn) "মুছুন" else "Backspace",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    // Live WhatsApp-style account match banner
                    if (matchedPeer != null) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                            modifier = Modifier.fillMaxWidth().testTag("dialer_matched_peer")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(10.dp)
                            ) {
                                UserAvatar(
                                    name = matchedPeer.displayName,
                                    photoUrl = matchedPeer.photoUrl,
                                    size = 38.dp,
                                    online = matchedPeer.presence == "online"
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(matchedPeer.displayName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1)
                                        Spacer(Modifier.width(4.dp))
                                        Icon(Icons.Default.Verified, contentDescription = "Callify", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
                                    }
                                    Text("ID: @${matchedPeer.username} • Callify", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                }
                                IconButton(onClick = {
                                    onDismiss()
                                    onStartChat(matchedPeer)
                                }) {
                                    Icon(Icons.Default.ChatBubble, contentDescription = "Chat", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    } else if (hasValidNumber) {
                        Text(
                            text = if (isBn) "Callify-তে এই নাম্বারটি নেই — ফোনের ডায়ালার দিয়ে কল, সেভ বা ইনভাইট করুন।"
                            else "Not on Callify yet — call via phone dialer, save, or invite.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    // Numeric keypad (48.dp+ touch targets)
                    val rows = listOf(
                        listOf("1" to "", "2" to "ABC", "3" to "DEF"),
                        listOf("4" to "GHI", "5" to "JKL", "6" to "MNO"),
                        listOf("7" to "PQRS", "8" to "TUV", "9" to "WXYZ"),
                        listOf("+" to "", "0" to "+", "#" to "")
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        rows.forEach { row ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly
                            ) {
                                row.forEach { (digit, sub) ->
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(width = 72.dp, height = 50.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                                            .clickable {
                                                if (rawNumber.length < 18) rawNumber += digit
                                            }
                                            .testTag("dialer_key_$digit")
                                    ) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text(digit, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                            if (sub.isNotEmpty()) {
                                                Text(sub, style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Call / Video / Save / Invite actions
                    if (matchedPeer != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    onDismiss()
                                    onStartCall(listOf(matchedPeer.userId), "voice")
                                },
                                modifier = Modifier.weight(1f).testTag("dialer_callify_audio_btn")
                            ) {
                                Icon(Icons.Default.Call, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (isBn) "অডিও" else "Audio", maxLines = 1)
                            }
                            Button(
                                onClick = {
                                    onDismiss()
                                    onStartCall(listOf(matchedPeer.userId), "video")
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                                modifier = Modifier.weight(1f).testTag("dialer_callify_video_btn")
                            ) {
                                Icon(Icons.Default.Videocam, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (isBn) "ভিডিও" else "Video", maxLines = 1)
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Button(
                                enabled = hasValidNumber,
                                onClick = {
                                    onDismiss()
                                    launchExternalDialer(context, fullNumber)
                                },
                                modifier = Modifier.weight(1.2f).testTag("dialer_phone_call_btn")
                            ) {
                                Icon(Icons.Default.Call, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (isBn) "কল" else "Call", maxLines = 1)
                            }
                            OutlinedButton(
                                enabled = hasValidNumber,
                                onClick = {
                                    onSaveNumber(fullNumber, "", fullNumber, null)
                                    onDismiss()
                                },
                                modifier = Modifier.weight(1f).testTag("dialer_save_btn")
                            ) {
                                Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(3.dp))
                                Text(if (isBn) "সেভ" else "Save", maxLines = 1)
                            }
                            OutlinedButton(
                                enabled = hasValidNumber,
                                onClick = { shareCallifyInvite(context, fullNumber, isBn) },
                                modifier = Modifier.weight(1f).testTag("dialer_invite_btn")
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                } else {
                    // Registered Callify Accounts list
                    if (peers.isEmpty()) {
                        Text(
                            if (isBn) "অন্য কোনো নিবন্ধিত Callify একাউন্ট পাওয়া যায়নি। ডায়ালপ্যাড থেকে যেকোনো নতুন নাম্বারে কল করুন বা আপনার বন্ধুদের ইনভাইট করুন।"
                            else "No other Callify accounts found yet. Use the Dialpad to call a new number or invite friends.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxWidth().height(260.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(peers, key = { it.userId }) { p ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        UserAvatar(name = p.displayName, photoUrl = p.photoUrl, size = 36.dp, online = p.presence == "online")
                                        Spacer(Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(p.displayName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(
                                                buildString {
                                                    append("@${p.username}")
                                                    if (p.phone.isNotBlank()) append(" • ${p.phone}")
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        IconButton(onClick = { onDismiss(); onStartCall(listOf(p.userId), "voice") }) {
                                            Icon(Icons.Default.Call, contentDescription = "Audio call", tint = MaterialTheme.colorScheme.primary)
                                        }
                                        IconButton(onClick = { onDismiss(); onStartCall(listOf(p.userId), "video") }) {
                                            Icon(Icons.Default.Videocam, contentDescription = "Video call", tint = MaterialTheme.colorScheme.secondary)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isBn) "বন্ধ করুন" else "Close")
            }
        }
    )
}
