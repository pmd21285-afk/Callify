package com.example.ui.components

import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.widget.MediaController
import android.widget.Toast
import android.widget.VideoView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.BrokenImage
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.SubcomposeAsyncImage
import com.example.data.ChatMediaRepository
import com.example.data.Message
import com.example.data.P2pTransferPhase
import com.example.data.P2pTransferProgress
import com.example.util.LocalMediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Extracts a real video frame thumbnail off the main thread for local files, content URIs, or HTTPS URLs.
 */
@Composable
fun rememberVideoThumbnail(source: String?, isRemote: Boolean): Bitmap? {
    val context = LocalContext.current
    var bitmap by remember(source) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(source) {
        if (source.isNullOrBlank()) {
            bitmap = null
            return@LaunchedEffect
        }
        bitmap = withContext(Dispatchers.IO) {
            val retriever = MediaMetadataRetriever()
            try {
                if (isRemote && source.startsWith("https://")) {
                    retriever.setDataSource(source, emptyMap())
                } else if (source.startsWith("/")) {
                    retriever.setDataSource(source)
                } else {
                    retriever.setDataSource(context, Uri.parse(source))
                }
                retriever.getFrameAtTime(500_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            } catch (_: Exception) {
                null
            } finally {
                try { retriever.release() } catch (_: Exception) {}
            }
        }
    }
    return bitmap
}

/**
 * Clean full-screen WhatsApp-style media preview with caption pill and emerald Send button.
 */
@Composable
fun MediaUploadPreviewDialog(
    uri: Uri,
    messageType: String,
    peerIsOnline: Boolean,
    hasRemotePeers: Boolean,
    onDismiss: () -> Unit,
    onSendP2p: (caption: String) -> Unit
) {
    val context = LocalContext.current
    val (fileName, _, sizeBytes) = remember(uri, messageType) {
        ChatMediaRepository.inspectUri(context, uri, messageType)
    }
    var caption by remember { mutableStateOf("") }

    val maxBytes = LocalMediaStore.maxSizeForType(messageType)
    val isOversizedNonImage = messageType != "image" && sizeBytes > maxBytes
    val sizeError = if (isOversizedNonImage) {
        "File is too large (max ${maxBytes / (1024L * 1024L)} MB)."
    } else {
        null
    }

    val videoThumb = if (messageType == "video") {
        rememberVideoThumbnail(uri.toString(), isRemote = false)
    } else null

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
        ) {
            // Center clean full-bleed media preview
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = 84.dp),
                contentAlignment = Alignment.Center
            ) {
                when (messageType) {
                    "image" -> {
                        SubcomposeAsyncImage(
                            model = uri,
                            contentDescription = "Selected photo preview",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize(),
                            loading = { CircularProgressIndicator(color = Color.White, modifier = Modifier.size(32.dp)) },
                            error = {
                                Icon(
                                    Icons.Default.BrokenImage,
                                    contentDescription = "Preview failed",
                                    tint = Color.White.copy(alpha = 0.7f),
                                    modifier = Modifier.size(48.dp)
                                )
                            }
                        )
                    }
                    "video" -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            if (videoThumb != null) {
                                Image(
                                    bitmap = videoThumb.asImageBitmap(),
                                    contentDescription = "Video preview",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            Surface(
                                shape = CircleShape,
                                color = Color.Black.copy(alpha = 0.6f),
                                modifier = Modifier.size(64.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Default.PlayArrow,
                                        contentDescription = "Video",
                                        tint = Color.White,
                                        modifier = Modifier.size(38.dp)
                                    )
                                }
                            }
                        }
                    }
                    else -> {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = Color(0xFF1A2227),
                            modifier = Modifier.padding(horizontal = 28.dp).fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(18.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(50.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Default.Description,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                                Spacer(Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = fileName,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = Color.White,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val sz = ChatMediaRepository.formatBytes(sizeBytes)
                                    if (sz.isNotBlank()) {
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            text = sz,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color.White.copy(alpha = 0.68f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Top-left minimal Close button
            val closeInt = remember { MutableInteractionSource() }
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.45f),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(12.dp)
                    .size(48.dp)
                    .waterPressScale(closeInt, pressedScale = 0.88f)
            ) {
                IconButton(
                    onClick = onDismiss,
                    interactionSource = closeInt,
                    modifier = Modifier.testTag("media_upload_cancel_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close",
                        tint = Color.White
                    )
                }
            }

            // Bottom WhatsApp-style caption pill + circular emerald Send button
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.55f))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (sizeError != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = sizeError,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(26.dp),
                        color = Color(0xFF1F2C33),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 13.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (caption.isEmpty()) {
                                Text(
                                    text = "Add a caption...",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = Color.White.copy(alpha = 0.6f),
                                    maxLines = 1
                                )
                            }
                            BasicTextField(
                                value = caption,
                                onValueChange = { caption = it.take(500) },
                                textStyle = MaterialTheme.typography.bodyLarge.copy(color = Color.White),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                maxLines = 3,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("media_caption_input")
                            )
                        }
                    }

                    val sendInt = remember { MutableInteractionSource() }
                    Surface(
                        shape = CircleShape,
                        color = if (sizeError == null) MaterialTheme.colorScheme.primary else Color.Gray,
                        shadowElevation = 3.dp,
                        modifier = Modifier
                            .size(50.dp)
                            .waterPressScale(sendInt, pressedScale = 0.86f)
                    ) {
                        IconButton(
                            enabled = sizeError == null,
                            onClick = { onSendP2p(caption.trim()) },
                            interactionSource = sendInt,
                            modifier = Modifier.testTag("media_upload_send_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = "Send",
                                tint = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Minimal WhatsApp-style inline transfer feedback.
 * Shows nothing when waiting to connect or already delivered (relying on clean chat ticks instead).
 */
@Composable
fun P2pTransferStatusBanner(
    message: Message,
    isMine: Boolean,
    hasLocalCopy: Boolean,
    transferProgress: P2pTransferProgress?,
    onCancelTransfer: () -> Unit,
    onRetryTransfer: () -> Unit
) {
    val activePhase = transferProgress?.phase
    val showActiveProgress = transferProgress != null &&
        activePhase == P2pTransferPhase.TRANSFERRING &&
        transferProgress.percent in 1..99
    val isFailed = activePhase == P2pTransferPhase.FAILED ||
        activePhase == P2pTransferPhase.FAILED_OFFLINE ||
        activePhase == P2pTransferPhase.CANCELLED ||
        (activePhase == null && (message.transferStatus == "failed_offline" || message.transferStatus == "cancelled"))

    when {
        showActiveProgress && transferProgress != null -> {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LinearProgressIndicator(
                    progress = { (transferProgress.percent / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier
                        .weight(1f)
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp)),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f)
                )
                Text(
                    text = "${transferProgress.percent}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                IconButton(
                    onClick = onCancelTransfer,
                    modifier = Modifier.testTag("p2p_cancel_${message.id}")
                ) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = "Cancel",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
        isFailed && isMine && hasLocalCopy -> {
            Row(
                modifier = Modifier.padding(top = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onRetryTransfer,
                    modifier = Modifier.testTag("p2p_retry_${message.id}")
                ) {
                    Icon(
                        Icons.Default.Refresh,
                        contentDescription = "Retry",
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Retry", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

/**
 * Renders shared image messages inline inside the chat bubble from device-local P2P storage
 * (or legacy HTTPS URL if present), with live progress, Cancel, Retry, and tap-to-zoom preview.
 */
@Composable
fun ChatImageBubbleContent(
    message: Message,
    isMine: Boolean,
    transferProgress: P2pTransferProgress? = null,
    onOpenFullScreen: () -> Unit,
    onCancelTransfer: () -> Unit = {},
    onRetryTransfer: () -> Unit = {}
) {
    val context = LocalContext.current
    val localFile = remember(
        message.id,
        message.storagePath,
        message.transferStatus,
        transferProgress?.phase
    ) {
        LocalMediaStore.resolveLocalFile(context, message)
    }
    val model: Any? = localFile ?: message.mediaUrl.takeIf { it.startsWith("https://") }

    Column {
        if (model != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.Black.copy(alpha = 0.25f))
                    .clickable(onClick = onOpenFullScreen)
                    .testTag("chat_image_${message.id}"),
                contentAlignment = Alignment.Center
            ) {
                SubcomposeAsyncImage(
                    model = model,
                    contentDescription = message.mediaLabel.ifBlank { "Shared image" },
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                    loading = {
                        CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 2.dp)
                    },
                    error = {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(12.dp)) {
                            Icon(Icons.Default.BrokenImage, contentDescription = "Image unavailable", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(4.dp))
                            Text("Tap to open", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(200.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF182226))
                    .testTag("chat_image_${message.id}"),
                contentAlignment = Alignment.Center
            ) {
                val isActivelyTransferring = transferProgress?.phase == P2pTransferPhase.TRANSFERRING ||
                    transferProgress?.phase == P2pTransferPhase.VERIFYING
                if (isActivelyTransferring) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(32.dp),
                            strokeWidth = 2.5.dp
                        )
                        Text(
                            text = "${transferProgress?.percent ?: 0}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.8f)
                        )
                    }
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.45f),
                            modifier = Modifier.size(46.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Download,
                                    contentDescription = "Loading image",
                                    tint = Color.White,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                        val sizeText = ChatMediaRepository.formatBytes(message.mediaSizeBytes)
                        if (sizeText.isNotBlank()) {
                            Text(
                                text = sizeText,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.7f)
                            )
                        }
                    }
                }
            }
        }

        P2pTransferStatusBanner(
            message = message,
            isMine = isMine,
            hasLocalCopy = localFile != null,
            transferProgress = transferProgress,
            onCancelTransfer = onCancelTransfer,
            onRetryTransfer = onRetryTransfer
        )
    }
}

/**
 * Renders shared video messages with a real local/remote frame thumbnail, play button overlay,
 * file size badge, live P2P progress, Cancel/Retry, and 1-tap full-screen playback + Downloads export.
 */
@Composable
fun ChatVideoBubbleContent(
    message: Message,
    isMine: Boolean,
    transferProgress: P2pTransferProgress? = null,
    onPlayVideo: () -> Unit,
    onDownloadVideo: () -> Unit,
    onCancelTransfer: () -> Unit = {},
    onRetryTransfer: () -> Unit = {}
) {
    val context = LocalContext.current
    val localFile = remember(
        message.id,
        message.storagePath,
        message.transferStatus,
        transferProgress?.phase
    ) {
        LocalMediaStore.resolveLocalFile(context, message)
    }
    val hasPlayable = localFile != null || message.mediaUrl.startsWith("https://")
    val thumbSource = localFile?.absolutePath ?: message.mediaUrl.takeIf { it.startsWith("https://") }
    val thumbnail = if (thumbSource != null) {
        rememberVideoThumbnail(thumbSource, isRemote = localFile == null)
    } else null
    val sizeText = ChatMediaRepository.formatBytes(message.mediaSizeBytes)

    Column {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(190.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF141414))
                .clickable(enabled = hasPlayable, onClick = onPlayVideo)
                .testTag("chat_video_${message.id}"),
            contentAlignment = Alignment.Center
        ) {
            if (thumbnail != null) {
                Image(
                    bitmap = thumbnail.asImageBitmap(),
                    contentDescription = message.mediaLabel.ifBlank { "Video thumbnail" },
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    Icons.Default.Videocam,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.25f),
                    modifier = Modifier.size(56.dp)
                )
            }

            if (hasPlayable) {
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.65f),
                    modifier = Modifier.size(52.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.PlayArrow, contentDescription = "Play video", tint = Color.White, modifier = Modifier.size(32.dp))
                    }
                }
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.55f))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (sizeText.isNotBlank()) "VIDEO • $sizeText" else "VIDEO",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold
                    )
                    IconButton(
                        onClick = onDownloadVideo,
                        modifier = Modifier.testTag("download_video_${message.id}")
                    ) {
                        Icon(Icons.Default.Download, contentDescription = "Save video to Downloads", tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                }
            } else {
                Text(
                    text = "Loading video…",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.78f),
                    modifier = Modifier.align(Alignment.BottomCenter).padding(8.dp)
                )
            }
        }

        P2pTransferStatusBanner(
            message = message,
            isMine = isMine,
            hasLocalCopy = localFile != null,
            transferProgress = transferProgress,
            onCancelTransfer = onCancelTransfer,
            onRetryTransfer = onRetryTransfer
        )
    }
}

/**
 * Renders shared PDF/document card with local save/export action and live P2P status.
 */
@Composable
fun ChatDocumentBubbleContent(
    message: Message,
    isMine: Boolean,
    transferProgress: P2pTransferProgress? = null,
    onDownloadOrOpen: () -> Unit,
    onCancelTransfer: () -> Unit = {},
    onRetryTransfer: () -> Unit = {}
) {
    val context = LocalContext.current
    val localFile = remember(
        message.id,
        message.storagePath,
        message.transferStatus,
        transferProgress?.phase
    ) {
        LocalMediaStore.resolveLocalFile(context, message)
    }
    val hasMedia = localFile != null || message.mediaUrl.startsWith("https://")
    val sizeText = ChatMediaRepository.formatBytes(message.mediaSizeBytes)

    val docName = message.mediaLabel.ifBlank { message.text }
    val ext = docName.substringAfterLast('.', "").uppercase().take(4).ifBlank { "FILE" }
    val badgeColor = when (ext) {
        "PDF" -> Color(0xFFDC2626)
        "DOC", "DOCX" -> Color(0xFF2563EB)
        "XLS", "XLSX" -> Color(0xFF16A34A)
        "PPT", "PPTX" -> Color(0xFFEA580C)
        "APK" -> Color(0xFF059669)
        else -> MaterialTheme.colorScheme.primary
    }

    Column {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.62f),
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = hasMedia) {
                    if (localFile != null) {
                        val opened = com.example.util.LocationAndFileHelper.openDocumentWithSystemViewer(
                            context, localFile, message.mediaMime
                        )
                        if (!opened) onDownloadOrOpen()
                    } else {
                        onDownloadOrOpen()
                    }
                }
        ) {
            Row(
                modifier = Modifier.padding(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = badgeColor.copy(alpha = 0.18f),
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = ext,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = badgeColor
                        )
                    }
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = docName,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = buildString {
                            if (sizeText.isNotBlank()) append("$sizeText • ")
                            append(ext)
                            append(" • ")
                            append(
                                when {
                                    localFile != null -> "Tap to open"
                                    hasMedia -> "Tap to download"
                                    else -> "Sending…"
                                }
                            )
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (hasMedia) {
                    IconButton(onClick = onDownloadOrOpen) {
                        Icon(
                            Icons.Default.Download,
                            contentDescription = "Save file",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        P2pTransferStatusBanner(
            message = message,
            isMine = isMine,
            hasLocalCopy = localFile != null,
            transferProgress = transferProgress,
            onCancelTransfer = onCancelTransfer,
            onRetryTransfer = onRetryTransfer
        )
    }
}

/**
 * Full-screen pinch-to-zoom Image Viewer with caption and zero-permission Downloads export.
 */
@Composable
fun FullScreenImageDialog(
    message: Message,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val localFile = remember(message.id, message.storagePath) {
        LocalMediaStore.resolveLocalFile(context, message)
    }
    val model: Any? = localFile ?: message.mediaUrl.takeIf { it.startsWith("https://") }
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            SubcomposeAsyncImage(
                model = model,
                contentDescription = message.mediaLabel.ifBlank { "Full-screen image" },
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val newScale = (scale * zoom).coerceIn(1f, 4f)
                            scale = newScale
                            offset = if (newScale > 1f) offset + pan else Offset.Zero
                        }
                    }
                    .graphicsLayer(
                        scaleX = scale,
                        scaleY = scale,
                        translationX = offset.x,
                        translationY = offset.y
                    ),
                loading = {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = Color.White)
                    }
                },
                error = {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.BrokenImage, contentDescription = "Failed to load", tint = Color.White, modifier = Modifier.size(48.dp))
                    }
                }
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(Color.Black.copy(alpha = 0.5f))
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                }
                Text(
                    text = message.mediaLabel.ifBlank { "Photo" },
                    color = Color.White,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = {
                    ChatMediaRepository.saveMediaToDevice(context, message)
                        .onSuccess { dest ->
                            Toast.makeText(context, "Saved to $dest", Toast.LENGTH_SHORT).show()
                        }.onFailure {
                            Toast.makeText(context, it.message ?: "Save failed", Toast.LENGTH_SHORT).show()
                        }
                }) {
                    Icon(Icons.Default.Download, contentDescription = "Save photo to Downloads", tint = Color.White)
                }
            }

            if (message.text.isNotBlank() && message.text != message.mediaLabel && message.text != "Photo") {
                Surface(
                    color = Color.Black.copy(alpha = 0.6f),
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                ) {
                    Text(
                        text = message.text,
                        color = Color.White,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        }
    }
}

/**
 * Full-screen Video Player using Android VideoView + MediaController (play/pause/seek controls)
 * reading directly from local P2P file storage (or legacy HTTPS URL).
 */
@Composable
fun FullScreenVideoDialog(
    message: Message,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val localFile = remember(message.id, message.storagePath) {
        LocalMediaStore.resolveLocalFile(context, message)
    }
    val playUri = remember(localFile, message.mediaUrl) {
        localFile?.let { Uri.fromFile(it) } ?: Uri.parse(message.mediaUrl)
    }
    var isBuffering by remember { mutableStateOf(true) }
    var playbackError by remember { mutableStateOf<String?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            if (playbackError == null) {
                var videoViewRef by remember { mutableStateOf<VideoView?>(null) }
                DisposableEffect(Unit) {
                    onDispose {
                        try { videoViewRef?.stopPlayback() } catch (_: Exception) {}
                    }
                }
                AndroidView(
                    factory = { ctx ->
                        VideoView(ctx).apply {
                            videoViewRef = this
                            val controller = MediaController(ctx)
                            controller.setAnchorView(this)
                            setMediaController(controller)
                            setVideoURI(playUri)
                            setOnPreparedListener { mp ->
                                isBuffering = false
                                mp.isLooping = false
                                start()
                            }
                            setOnErrorListener { _, what, extra ->
                                isBuffering = false
                                playbackError = "Unable to play video (code $what/$extra). Try saving to Downloads."
                                true
                            }
                        }
                    },
                    modifier = Modifier.fillMaxSize().align(Alignment.Center)
                )
            } else {
                Column(
                    modifier = Modifier.align(Alignment.Center).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(playbackError ?: "Playback failed", color = Color.White, style = MaterialTheme.typography.bodyMedium)
                    if (localFile == null && message.mediaUrl.startsWith("https://")) {
                        Button(onClick = {
                            try {
                                context.startActivity(Intent(Intent.ACTION_VIEW, playUri))
                            } catch (_: Exception) {
                                Toast.makeText(context, "No video app found", Toast.LENGTH_SHORT).show()
                            }
                        }) {
                            Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Open Externally")
                        }
                    }
                }
            }

            if (isBuffering && playbackError == null) {
                CircularProgressIndicator(color = Color.White, modifier = Modifier.align(Alignment.Center))
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(Color.Black.copy(alpha = 0.55f))
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                }
                Text(
                    text = message.mediaLabel.ifBlank { "Video" },
                    color = Color.White,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = {
                    ChatMediaRepository.saveMediaToDevice(context, message)
                        .onSuccess { dest ->
                            Toast.makeText(context, "Saved to $dest", Toast.LENGTH_SHORT).show()
                        }.onFailure {
                            Toast.makeText(context, it.message ?: "Save failed", Toast.LENGTH_SHORT).show()
                        }
                }) {
                    Icon(Icons.Default.Download, contentDescription = "Save video to Downloads", tint = Color.White)
                }
            }
        }
    }
}
