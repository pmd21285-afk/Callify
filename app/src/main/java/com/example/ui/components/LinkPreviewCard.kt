package com.example.ui.components

import android.content.Intent
import android.net.Uri
import android.widget.Toast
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
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.util.QrCodeUtil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap

data class LinkPreviewData(
    val url: String,
    val domain: String,
    val title: String,
    val description: String = "",
    val imageUrl: String = "",
    val actionLabel: String = "Open link",
    val isCallifyLink: Boolean = false
)

object LinkPreviewHelper {
    private val URL_REGEX = Regex("""https?://[^\s<>"{}|\\^`\[\]]+""", RegexOption.IGNORE_CASE)
    private val OG_TITLE_REGEX = Regex("""<meta[^>]+property=["']og:title["'][^>]+content=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    private val OG_TITLE_REV_REGEX = Regex("""<meta[^>]+content=["']([^"']+)["'][^>]+property=["']og:title["']""", RegexOption.IGNORE_CASE)
    private val OG_DESC_REGEX = Regex("""<meta[^>]+property=["']og:description["'][^>]+content=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    private val OG_DESC_REV_REGEX = Regex("""<meta[^>]+content=["']([^"']+)["'][^>]+property=["']og:description["']""", RegexOption.IGNORE_CASE)
    private val OG_IMAGE_REGEX = Regex("""<meta[^>]+property=["']og:image["'][^>]+content=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    private val OG_IMAGE_REV_REGEX = Regex("""<meta[^>]+content=["']([^"']+)["'][^>]+property=["']og:image["']""", RegexOption.IGNORE_CASE)
    private val HTML_TITLE_REGEX = Regex("""<title[^>]*>([^<]+)</title>""", RegexOption.IGNORE_CASE)

    private val cache = ConcurrentHashMap<String, LinkPreviewData>()

    fun extractFirstUrl(text: String): String? {
        if (text.isBlank()) return null
        val match = URL_REGEX.find(text)?.value ?: return null
        return match.trimEnd('.', ',', ')', ']', ';', '!', '?')
    }

    fun extractDomain(url: String): String {
        return runCatching {
            val host = URL(url).host.lowercase()
            host.removePrefix("www.")
        }.getOrElse { "" }
    }

    fun decodeHtmlEntities(raw: String): String = raw
        .replace("&amp;", "&")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&apos;", "'")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .trim()

    fun parseOpenGraph(url: String, html: String): LinkPreviewData {
        val domain = extractDomain(url)
        val rawTitle = OG_TITLE_REGEX.find(html)?.groupValues?.getOrNull(1)
            ?: OG_TITLE_REV_REGEX.find(html)?.groupValues?.getOrNull(1)
            ?: HTML_TITLE_REGEX.find(html)?.groupValues?.getOrNull(1)
            ?: domain.ifBlank { "Shared link" }
        val rawDesc = OG_DESC_REGEX.find(html)?.groupValues?.getOrNull(1)
            ?: OG_DESC_REV_REGEX.find(html)?.groupValues?.getOrNull(1)
            ?: ""
        val rawImg = OG_IMAGE_REGEX.find(html)?.groupValues?.getOrNull(1)
            ?: OG_IMAGE_REV_REGEX.find(html)?.groupValues?.getOrNull(1)
            ?: ""
        val safeImg = if (rawImg.startsWith("https://")) decodeHtmlEntities(rawImg) else ""
        val actionLabel = when {
            domain.contains("wa.me") || domain.contains("whatsapp") -> "Start chatting"
            domain.contains("callify") -> "Open in Callify"
            else -> "Open link"
        }
        return LinkPreviewData(
            url = url,
            domain = domain,
            title = decodeHtmlEntities(rawTitle).take(120),
            description = decodeHtmlEntities(rawDesc).take(220),
            imageUrl = safeImg,
            actionLabel = actionLabel
        )
    }

    fun buildInstantPreview(url: String): LinkPreviewData {
        val domain = extractDomain(url)
        val parsedQr = QrCodeUtil.parseAndValidatePayload(url)
        if (parsedQr != null) {
            return LinkPreviewData(
                url = url,
                domain = domain.ifBlank { "callify.app" },
                title = "Connect on Callify",
                description = "Tap to view profile, send a friend request, or start chatting securely on Callify.",
                actionLabel = "Start chatting",
                isCallifyLink = true
            )
        }
        val title = when {
            domain.contains("wa.me") -> "Share on WhatsApp"
            domain.contains("youtube.com") || domain.contains("youtu.be") -> "YouTube Video"
            domain.contains("github.com") -> "GitHub Repository"
            domain.isNotBlank() -> domain
            else -> "Shared link"
        }
        val desc = when {
            domain.contains("wa.me") -> "Start a direct chat on WhatsApp."
            else -> ""
        }
        val action = if (domain.contains("wa.me")) "Start chatting" else "Open link"
        return LinkPreviewData(
            url = url,
            domain = domain,
            title = title,
            description = desc,
            actionLabel = action
        )
    }

    suspend fun fetchPreview(url: String): LinkPreviewData {
        cache[url]?.let { return it }
        val instant = buildInstantPreview(url)
        if (instant.isCallifyLink || !url.startsWith("https://")) {
            cache[url] = instant
            return instant
        }
        return withContext(Dispatchers.IO) {
            var conn: HttpURLConnection? = null
            val result = try {
                conn = (URL(url).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    instanceFollowRedirects = true
                    connectTimeout = 4000
                    readTimeout = 4000
                    setRequestProperty("User-Agent", "CallifyBot/1.0 (+link-preview)")
                }
                if (conn.responseCode in 200..299) {
                    val contentType = conn.contentType.orEmpty().lowercase()
                    if (contentType.contains("text/html") || contentType.isBlank()) {
                        val buffer = ByteArray(128 * 1024)
                        val input = conn.inputStream
                        var total = 0
                        while (total < buffer.size) {
                            val read = input.read(buffer, total, buffer.size - total)
                            if (read <= 0) break
                            total += read
                        }
                        val html = String(buffer, 0, total, Charsets.UTF_8)
                        parseOpenGraph(url, html)
                    } else {
                        instant
                    }
                } else {
                    instant
                }
            } catch (_: Exception) {
                instant
            } finally {
                conn?.disconnect()
            }
            cache[url] = result
            result
        }
    }
}

@Composable
fun RichLinkPreviewMessageContent(
    text: String,
    url: String,
    textColor: Color,
    isMine: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var preview by remember(url) { mutableStateOf(LinkPreviewHelper.buildInstantPreview(url)) }
    var imageFailed by remember(url) { mutableStateOf(false) }

    LaunchedEffect(url) {
        preview = LinkPreviewHelper.fetchPreview(url)
    }

    val openUrl: () -> Unit = {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            context.startActivity(intent)
        }.onFailure {
            Toast.makeText(context, "No app available to open link", Toast.LENGTH_SHORT).show()
        }
    }

    val linkColor = MaterialTheme.colorScheme.primary
    val annotated = remember(text, url, textColor, linkColor) {
        buildAnnotatedString {
            append(text)
            val start = text.indexOf(url)
            if (start >= 0) {
                addStyle(
                    style = SpanStyle(
                        color = linkColor,
                        textDecoration = TextDecoration.Underline,
                        fontWeight = FontWeight.Medium
                    ),
                    start = start,
                    end = start + url.length
                )
            }
        }
    }

    Column(modifier = modifier.fillMaxWidth().testTag("link_preview_card")) {
        // Rich OpenGraph preview header card (mirrors WhatsApp rich link preview card)
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = if (isMine) 0.30f else 0.55f),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = openUrl)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (preview.imageUrl.isNotBlank() && !imageFailed) {
                    AsyncImage(
                        model = preview.imageUrl,
                        contentDescription = preview.title,
                        contentScale = ContentScale.Crop,
                        onError = { imageFailed = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(148.dp)
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                    )
                }
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (preview.isCallifyLink) {
                            Icon(
                                imageVector = Icons.Default.Verified,
                                contentDescription = "Callify link",
                                tint = linkColor,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        Text(
                            text = preview.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = textColor,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (preview.description.isNotBlank()) {
                        Text(
                            text = preview.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (preview.domain.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(top = 2.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Link,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = preview.domain,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(6.dp))

        // Message text with highlighted clickable link
        Text(
            text = annotated,
            style = MaterialTheme.typography.bodyLarge,
            color = textColor,
            modifier = Modifier.clickable(onClick = openUrl)
        )

        Spacer(Modifier.height(6.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = openUrl)
                .padding(top = 6.dp, bottom = 2.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = preview.actionLabel,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = linkColor
            )
        }
    }
}
