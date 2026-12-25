package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.theme.CallRed
import com.example.ui.theme.CallifyEmerald
import com.example.util.LocationAndFileHelper
import com.example.util.LocationPayload
import java.util.Locale

/**
 * Clean map-style Location & Live Location chat bubble (zero paid Maps API required).
 * Tapping opens free Maps app / OpenStreetMap. Sender can stop Live Location anytime.
 */
@Composable
fun ChatLocationBubbleContent(
    rawPayload: String,
    isMine: Boolean,
    isBn: Boolean,
    onStopLiveLocation: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val payload = LocationPayload.parse(rawPayload)
    if (payload == null) {
        Text(
            text = rawPayload.ifBlank { "Shared location" },
            style = MaterialTheme.typography.bodyMedium
        )
        return
    }
    val currentlyLive = payload.isCurrentlyLive()
    val remainingMins = payload.remainingMinutes()
    val coordLabel = String.format(Locale.US, "%.5f, %.5f", payload.latitude, payload.longitude)

    val pulseTransition = rememberInfiniteTransition(label = "live_loc_pulse")
    val pulseRadius by pulseTransition.animateFloat(
        initialValue = 16f,
        targetValue = 42f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_r"
    )
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 0.55f,
        targetValue = 0.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_a"
    )

    Column(modifier = Modifier.width(236.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(132.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(
                    Brush.linearGradient(
                        listOf(Color(0xFF0C2229), Color(0xFF0E2F2A), Color(0xFF091B20))
                    )
                )
                .clickable { LocationAndFileHelper.openInMaps(context, payload) }
                .testTag("location_bubble_card")
        ) {
            // Stylized zero-cost vector street grid background
            Canvas(modifier = Modifier.fillMaxSize()) {
                val gridColor = Color(0xFF285950).copy(alpha = 0.45f)
                val roadColor = Color(0xFF3E7B6E).copy(alpha = 0.55f)
                val step = 28.dp.toPx()
                var x = 0f
                while (x < size.width) {
                    drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
                    x += step
                }
                var y = 0f
                while (y < size.height) {
                    drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                    y += step
                }
                drawLine(roadColor, Offset(0f, size.height * 0.65f), Offset(size.width, size.height * 0.25f), strokeWidth = 7f, cap = StrokeCap.Round)
                drawLine(roadColor, Offset(size.width * 0.2f, 0f), Offset(size.width * 0.78f, size.height), strokeWidth = 5f, cap = StrokeCap.Round)

                if (currentlyLive) {
                    drawCircle(
                        color = CallifyEmerald.copy(alpha = pulseAlpha),
                        radius = pulseRadius,
                        center = Offset(size.width / 2f, size.height / 2f)
                    )
                }
            }

            // Center glowing pin
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(if (currentlyLive) CallifyEmerald else Color(0xFFEF4444)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.LocationOn,
                    contentDescription = "Location pin",
                    tint = Color.White,
                    modifier = Modifier.size(24.dp)
                )
            }

            // Live pill badge
            if (payload.isLive) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (currentlyLive) CallifyEmerald else Color(0xFF374151),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                ) {
                    Text(
                        text = if (currentlyLive) {
                            if (isBn) "লাইভ • ${remainingMins}মিনিট" else "LIVE • ${remainingMins}m left"
                        } else {
                            if (isBn) "লাইভ শেষ" else "Live ended"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (currentlyLive) Color(0xFF032114) else Color.White,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
        }

        Spacer(Modifier.height(6.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { LocationAndFileHelper.openInMaps(context, payload) },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (payload.isLive) {
                        if (isBn) "লাইভ লোকেশন" else "Live Location"
                    } else {
                        if (isBn) "বর্তমান লোকেশন" else "Current Location"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (payload.accuracyMeters > 0f) {
                        "$coordLabel (±${payload.accuracyMeters.toInt()}m)"
                    } else {
                        coordLabel
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = Icons.Default.OpenInNew,
                contentDescription = "Open in Maps",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
        }

        if (isMine && currentlyLive && onStopLiveLocation != null) {
            Spacer(Modifier.height(6.dp))
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = CallRed.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, CallRed.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onStopLiveLocation)
                    .testTag("stop_live_location_button")
            ) {
                Row(
                    modifier = Modifier.padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.StopCircle, contentDescription = null, tint = CallRed, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (isBn) "শেয়ার বন্ধ করুন" else "Stop sharing",
                        style = MaterialTheme.typography.labelMedium,
                        color = CallRed,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
fun ShareLocationDialog(
    isBn: Boolean,
    onShareCurrent: () -> Unit,
    onShareLive: (durationMinutes: Long) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.MyLocation, contentDescription = null, tint = CallifyEmerald) },
        title = { Text(if (isBn) "লোকেশন শেয়ার করুন" else "Share Location") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (isBn) "শুধুমাত্র এই চ্যাটের সদস্যরা আপনার লোকেশন দেখতে পারবেন।" else "Only members of this chat can see your shared location.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(4.dp))
                Button(
                    onClick = onShareCurrent,
                    colors = ButtonDefaults.buttonColors(containerColor = CallifyEmerald, contentColor = Color(0xFF032114)),
                    modifier = Modifier.fillMaxWidth().testTag("share_current_location_btn")
                ) {
                    Icon(Icons.Default.LocationOn, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (isBn) "বর্তমান লোকেশন পাঠান" else "Send current location")
                }
                Text(
                    text = if (isBn) "লাইভ লোকেশন শেয়ার করুন:" else "Share live location for:",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 6.dp)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(15L to "15m", 60L to "1h", 480L to "8h").forEach { (mins, label) ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onShareLive(mins) }
                        ) {
                            Box(Modifier.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                                Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isBn) "বাতিল" else "Cancel")
            }
        }
    )
}
