package com.example.ui.components

import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.CallifyConstants
import com.example.util.StickersStore
import java.io.File

/**
 * Interactive Emoji & Sticker Panel with categorized Unicode Emojis, Recent, Favorites,
 * built-in expressive packs, and Custom gallery stickers.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun StickerPanel(
    isBn: Boolean,
    onSendBuiltinSticker: (String) -> Unit,
    onSendCustomSticker: (File) -> Unit,
    onFavoriteToggled: (Boolean) -> Unit,
    onClose: () -> Unit,
    onInsertEmoji: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val rev by StickersStore.revision.collectAsStateWithLifecycle()
    var selectedTab by remember { mutableStateOf("emojis") }
    var selectedEmojiCat by remember { mutableStateOf(0) }

    val recents = remember(rev) { StickersStore.getRecents(context) }
    val favorites = remember(rev) { StickersStore.getFavorites(context) }
    val customPaths = remember(rev) { StickersStore.getCustomPaths(context) }

    val customPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            StickersStore.addCustomSticker(context, uri)
            selectedTab = "custom"
        }
    }

    Surface(
        shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 4.dp,
        modifier = modifier
            .fillMaxWidth()
            .height(280.dp)
            .testTag("sticker_panel")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Tabs bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StickerTabChip(
                        label = "😀 Emoji",
                        selected = selectedTab == "emojis",
                        onClick = { selectedTab = "emojis" }
                    )
                    StickerTabChip(
                        label = "Recent",
                        icon = { Icon(Icons.Default.History, contentDescription = "Recent", modifier = Modifier.size(16.dp)) },
                        selected = selectedTab == "recent",
                        onClick = { selectedTab = "recent" }
                    )
                    StickerTabChip(
                        label = "Fav",
                        icon = { Icon(Icons.Default.Favorite, contentDescription = "Favorites", modifier = Modifier.size(16.dp)) },
                        selected = selectedTab == "favorites",
                        onClick = { selectedTab = "favorites" }
                    )
                    StickersStore.builtinPacks.forEach { pack ->
                        StickerTabChip(
                            label = pack.icon,
                            selected = selectedTab == pack.id,
                            onClick = { selectedTab = pack.id }
                        )
                    }
                    StickerTabChip(
                        label = if (isBn) "কাস্টম" else "My",
                        selected = selectedTab == "custom",
                        onClick = { selectedTab = "custom" }
                    )
                }
                IconButton(onClick = onClose) {
                    Icon(Icons.Default.Close, contentDescription = "Close stickers")
                }
            }

            if (selectedTab == "emojis") {
                Column(modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CallifyConstants.EMOJI_CATEGORIES.forEachIndexed { idx, (icon, _) ->
                            Surface(
                                shape = CircleShape,
                                color = if (selectedEmojiCat == idx) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable { selectedEmojiCat = idx }
                            ) {
                                Text(
                                    text = icon,
                                    fontSize = 19.sp,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                    val emojiList = CallifyConstants.EMOJI_CATEGORIES.getOrElse(selectedEmojiCat) {
                        CallifyConstants.EMOJI_CATEGORIES.first()
                    }.second
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(8),
                        contentPadding = PaddingValues(bottom = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.fillMaxSize().testTag("emoji_picker_grid")
                    ) {
                        items(emojiList, key = { "$selectedEmojiCat:$it" }) { emoji ->
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onInsertEmoji(emoji) },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(text = emoji, fontSize = 24.sp)
                            }
                        }
                    }
                }
            } else if (selectedTab == "custom") {
                Column(modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                customPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                            .padding(vertical = 2.dp)
                            .testTag("add_custom_sticker_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (isBn) "গ্যালারি থেকে নিজের স্টিকার যোগ করুন" else "Add custom sticker from Gallery",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    if (customPaths.isEmpty()) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = if (isBn) "এখনো কোনো কাস্টম স্টিকার নেই" else "No custom stickers yet",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(4),
                            contentPadding = PaddingValues(bottom = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(customPaths, key = { it }) { path ->
                                val bmp = remember(path) {
                                    runCatching { BitmapFactory.decodeFile(path)?.asImageBitmap() }.getOrNull()
                                }
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                    modifier = Modifier
                                        .size(72.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .combinedClickable(
                                            onClick = { onSendCustomSticker(File(path)) },
                                            onLongClick = { StickersStore.removeCustomSticker(context, path) }
                                        )
                                ) {
                                    if (bmp != null) {
                                        Image(
                                            bitmap = bmp,
                                            contentDescription = "Custom sticker",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                val itemsToShow = when (selectedTab) {
                    "recent" -> recents
                    "favorites" -> favorites
                    else -> StickersStore.builtinPacks.firstOrNull { it.id == selectedTab }?.stickers.orEmpty()
                }
                if (itemsToShow.isEmpty()) {
                    Box(Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
                        Text(
                            text = when (selectedTab) {
                                "recent" -> if (isBn) "আপনার পাঠানো স্টিকার এখানে দেখাবে" else "Stickers you send will appear here"
                                "favorites" -> if (isBn) "ফেভারিট করতে যেকোনো স্টিকারে লং-প্রেস করুন" else "Long-press any sticker to save as favorite"
                                else -> ""
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(4),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(itemsToShow, key = { "$selectedTab:$it" }) { sticker ->
                            val isFav = sticker in favorites
                            Box(
                                modifier = Modifier
                                    .height(68.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f))
                                    .combinedClickable(
                                        onClick = {
                                            StickersStore.recordRecent(context, sticker)
                                            onSendBuiltinSticker(sticker)
                                        },
                                        onLongClick = {
                                            val added = StickersStore.toggleFavorite(context, sticker)
                                            onFavoriteToggled(added)
                                        }
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(text = sticker, fontSize = 36.sp)
                                if (isFav) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(4.dp)
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFFEF4444))
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StickerTabChip(
    label: String,
    selected: Boolean,
    icon: (@Composable () -> Unit)? = null,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
        border = if (selected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)) else null,
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            if (icon != null) {
                icon()
            } else {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun StickerBubbleContent(stickerText: String) {
    Box(
        modifier = Modifier
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .size(112.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text = stickerText, fontSize = 84.sp, textAlign = TextAlign.Center)
    }
}
