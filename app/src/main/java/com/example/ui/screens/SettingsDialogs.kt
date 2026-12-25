package com.example.ui.screens

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.data.BlockedEntry
import com.example.data.CallifyConstants
import com.example.data.ContactEntry
import com.example.data.UserProfile
import com.example.ui.components.QrProfileMatrix
import com.example.util.CallifyRingtonePlayer
import com.example.util.DevicePhoneContact

@Composable
fun OptionPickerDialog(
    title: String,
    options: List<Pair<String, String>>,
    selectedKey: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                options.forEach { (key, label) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onSelect(key)
                                onDismiss()
                            }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = selectedKey == key,
                            onClick = {
                                onSelect(key)
                                onDismiss()
                            }
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(label, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

@Composable
fun RingtonePickerDialog(
    initialTone: String,
    previewPlayer: CallifyRingtonePlayer,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedTone by remember { mutableStateOf(initialTone) }
    AlertDialog(
        onDismissRequest = {
            previewPlayer.stopRinging()
            onDismiss()
        },
        title = { Text("Notification & Call Ringtone") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                CallifyConstants.RINGTONE_PRESETS.forEach { preset ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                selectedTone = preset
                                previewPlayer.previewTone(preset)
                            }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = selectedTone == preset,
                            onClick = {
                                selectedTone = preset
                                previewPlayer.previewTone(preset)
                            }
                        )
                        Text(preset, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        IconButton(onClick = { previewPlayer.previewTone(preset) }) {
                            Icon(Icons.Default.PlayArrow, contentDescription = "Preview $preset")
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                previewPlayer.stopRinging()
                onSave(selectedTone)
                onDismiss()
            }) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = {
                previewPlayer.stopRinging()
                onDismiss()
            }) { Text("Cancel") }
        }
    )
}

@Composable
fun QrDialog(username: String, currentUserId: String, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Callify QR Profile") },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                QrProfileMatrix("callify://u/${username.ifBlank { currentUserId }}")
                Spacer(Modifier.height(10.dp))
                Text("@${username.ifBlank { "user" }}", fontWeight = FontWeight.Bold)
                Text("Share this code to connect on Callify", style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } }
    )
}

@Composable
fun BlockedUsersDialog(
    blockedList: List<BlockedEntry>,
    onUnblockUser: (String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Blocked Users & Callers") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (blockedList.isEmpty()) Text("No blocked users.", style = MaterialTheme.typography.bodySmall)
                blockedList.forEach { b ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(b.displayName, modifier = Modifier.weight(1f))
                        TextButton(onClick = { onUnblockUser(b.blockedUid) }) { Text("Unblock") }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

@Composable
fun ContactsSyncDialog(
    contactsList: List<ContactEntry>,
    deviceContacts: List<DevicePhoneContact>,
    onAddContact: (name: String, username: String, phone: String) -> Unit,
    onDismiss: () -> Unit
) {
    var cName by remember { mutableStateOf("") }
    var cUser by remember { mutableStateOf("") }
    var cPhone by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Contacts & Sync") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(cName, { cName = it }, label = { Text("Name") }, singleLine = true)
                OutlinedTextField(cUser, { cUser = it }, label = { Text("Username (optional)") }, singleLine = true)
                OutlinedTextField(cPhone, { cPhone = it }, label = { Text("Phone (optional)") }, singleLine = true)
                if (contactsList.isNotEmpty()) {
                    Text("Saved (${contactsList.size})", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    contactsList.take(5).forEach {
                        Text("• ${it.displayName} ${it.phone}", style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (deviceContacts.isNotEmpty()) {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    Text("From Device (${deviceContacts.size})", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    LazyColumn(modifier = Modifier.fillMaxWidth().height(150.dp)) {
                        items(deviceContacts, key = { "${it.name}|${it.phone}" }) { dc ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(dc.name, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium, maxLines = 1)
                                    Text(dc.phone, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                TextButton(onClick = { onAddContact(dc.name, "", dc.phone) }) { Text("Save") }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = cName.isNotBlank(), onClick = {
                onAddContact(cName, cUser, cPhone)
                cName = ""; cUser = ""; cPhone = ""
            }) { Text("Add") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

@Composable
fun SupportSubmissionDialog(
    title: String,
    defaultReason: String,
    onSubmit: (reason: String, details: String) -> Unit,
    onDismiss: () -> Unit
) {
    var reason by remember { mutableStateOf(defaultReason) }
    var details by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(reason, { reason = it }, label = { Text("Subject / Reason") }, singleLine = true)
                OutlinedTextField(details, { details = it }, label = { Text("Message / Details") }, maxLines = 4)
            }
        },
        confirmButton = {
            TextButton(enabled = reason.trim().length >= 2, onClick = {
                onSubmit(reason.trim(), details.trim())
                onDismiss()
            }) { Text("Send") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun InfoMessageDialog(
    title: String,
    body: String,
    showLogo: Boolean = false,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(
                horizontalAlignment = if (showLogo) Alignment.CenterHorizontally else Alignment.Start,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (showLogo) {
                    Image(
                        painter = painterResource(R.drawable.callify_logo),
                        contentDescription = "Callify logo",
                        modifier = Modifier.size(68.dp).clip(RoundedCornerShape(16.dp))
                    )
                    Text(
                        "CALLIFY v${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = if (showLogo) TextAlign.Center else TextAlign.Start
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("OK") } }
    )
}

@Composable
fun DeleteAccountDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Delete Account?") },
        text = {
            Text(
                "This hides your Callify profile from discovery and permanently removes your Firebase Authentication sign-in account. You may need to re-verify OTP if your login session is old.",
                style = MaterialTheme.typography.bodySmall
            )
        },
        confirmButton = {
            TextButton(onClick = { onDismiss(); onConfirm() }) {
                Text("Delete", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
