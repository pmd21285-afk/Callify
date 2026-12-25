package com.example.data

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import com.example.util.LocalMediaStore
import java.util.Locale

object ChatMediaRepository {

    fun inspectUri(context: Context, uri: Uri, fallbackType: String): Triple<String, String, Long> =
        LocalMediaStore.inspectUri(context, uri, fallbackType)

    internal fun maxSizeForType(messageType: String): Long =
        LocalMediaStore.maxSizeForType(messageType)

    fun formatBytes(bytes: Long): String = when {
        bytes <= 0L -> ""
        bytes < 1024L -> "$bytes B"
        bytes < 1024L * 1024L -> "${bytes / 1024L} KB"
        else -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
    }

    /**
     * Zero-cost local save/export:
     * 1. If the media is stored locally on device (P2P WebRTC), exports via MediaStore to Downloads/Callify.
     * 2. If a legacy HTTPS URL exists, enqueues Android DownloadManager.
     */
    fun saveMediaToDevice(context: Context, message: Message): Result<String> {
        val localFile = LocalMediaStore.resolveLocalFile(context, message)
        if (localFile != null) {
            val fileName = message.mediaLabel.ifBlank { localFile.name }
            val mime = message.mediaMime.takeIf { it.isNotBlank() }
            return LocalMediaStore.exportToDownloads(
                context = context,
                sourceFile = localFile,
                fileName = fileName,
                mimeType = mime
            )
        }
        if (message.mediaUrl.startsWith("https://")) {
            return downloadMediaToDevice(
                context = context,
                downloadUrl = message.mediaUrl,
                fileName = message.mediaLabel.ifBlank { "callify_${message.messageType}" },
                mimeType = message.mediaMime.takeIf { it.isNotBlank() }
            ).map { "Downloads/Callify/${LocalMediaStore.sanitizeFileName(message.mediaLabel)}" }
        }
        return Result.failure(IllegalStateException("Media file is not available locally on this device yet."))
    }

    /**
     * Zero-permission download into the device's public Downloads folder using Android DownloadManager (legacy HTTPS fallback).
     */
    fun downloadMediaToDevice(
        context: Context,
        downloadUrl: String,
        fileName: String,
        mimeType: String?
    ): Result<Long> {
        if (!downloadUrl.startsWith("https://")) {
            return Result.failure(IllegalArgumentException("No remote HTTPS URL available for this item."))
        }
        return try {
            val safeName = LocalMediaStore.sanitizeFileName(fileName)
            val request = DownloadManager.Request(Uri.parse(downloadUrl))
                .setTitle(safeName)
                .setDescription("Downloading from Callify")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "Callify/$safeName")
            if (!mimeType.isNullOrBlank()) {
                request.setMimeType(mimeType)
            }
            val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            Result.success(dm.enqueue(request))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
