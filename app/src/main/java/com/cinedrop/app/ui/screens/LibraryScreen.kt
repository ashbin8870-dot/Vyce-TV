package com.cinedrop.app.ui.screens

import android.content.ActivityNotFoundException
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.cinedrop.app.data.model.MediaCategory
import com.cinedrop.app.data.model.MediaSourceConfig
import com.cinedrop.app.data.model.SourceType
import com.cinedrop.app.data.model.UiState
import com.cinedrop.app.data.model.WatchlistItem
import com.cinedrop.app.data.remote.LocalMediaRecord
import com.cinedrop.app.ui.theme.AmberCoral
import com.cinedrop.app.ui.theme.AmoledBlack
import com.cinedrop.app.ui.theme.AmoledCardBorder
import com.cinedrop.app.ui.theme.AmoledElevated
import com.cinedrop.app.ui.theme.AmoledSurface
import com.cinedrop.app.ui.theme.ElectricViolet
import com.cinedrop.app.ui.theme.LiveCrimson
import com.cinedrop.app.ui.theme.SoftViolet
import com.cinedrop.app.ui.theme.TextSecondary
import com.cinedrop.app.ui.theme.WarmAmber
import com.cinedrop.app.ui.tv.rememberIsTvDevice
import com.cinedrop.app.ui.tv.tvFocusRing

private enum class LibrarySourceMode(val label: String, val type: SourceType) {
    DIRECT("Direct Stream", SourceType.DIRECT_STREAM),
    TORRENT("Torrent / Magnet", SourceType.TORRENT_SOURCE),
    HTML("HTML5 / Embed", SourceType.HTML_STREAM)
}

private enum class LibraryCollectionTab(val label: String) {
    FAVORITES("Favorites"),
    WATCHLIST("Watchlist")
}

@Composable
fun LibraryScreen(
    watchlistState: UiState<List<WatchlistItem>>,
    favoritesState: UiState<List<LocalMediaRecord>>,
    sourcesState: UiState<List<MediaSourceConfig>>,
    activeAddonsCount: Int,
    onOpenAddonsManager: () -> Unit,
    onPlayLocalVideo: (Uri) -> Unit,
    onPlayTorrentBytes: (title: String, bytes: ByteArray) -> Unit,
    onOpenWatchlistItem: (WatchlistItem) -> Unit,
    onRemoveWatchlistItem: (WatchlistItem) -> Unit,
    onOpenFavoriteItem: (LocalMediaRecord) -> Unit,
    onRemoveFavoriteItem: (LocalMediaRecord) -> Unit,
    onSaveSource: (name: String, type: SourceType, url: String) -> Unit,
    onDeleteSource: (MediaSourceConfig) -> Unit,
    onPlayDirectUrl: (title: String, url: String, forceExternal: Boolean) -> Unit,
    onPlayTorrentUrl: (title: String, url: String) -> Unit,
    onPlayHtmlStream: (title: String, htmlOrUrl: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isTv = rememberIsTvDevice()
    val horizontalInset = if (isTv) 32.dp else 16.dp

    var selectedTab by remember { mutableStateOf(LibraryCollectionTab.FAVORITES) }
    var streamName by remember { mutableStateOf("") }
    var streamUrl by remember { mutableStateOf("") }
    var selectedMode by remember { mutableStateOf(LibrarySourceMode.DIRECT) }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            onPlayLocalVideo(uri)
        }
    }

    val fallbackVideoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            onPlayLocalVideo(uri)
        }
    }

    val torrentFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val bytes = runCatching {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            }.getOrNull()
            if (bytes != null && bytes.isNotEmpty()) {
                onPlayTorrentBytes(uri.lastPathSegment ?: "Local Torrent", bytes)
            } else {
                Toast.makeText(context, "Unable to read .torrent file", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val favoriteCount = (favoritesState as? UiState.Success)?.data?.size ?: 0
    val watchlistCount = (watchlistState as? UiState.Success)?.data?.size ?: 0
    val customSources = (sourcesState as? UiState.Success)?.data.orEmpty()
        .filterNot { it.sourceType == SourceType.STREMIO_ADDON.name }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(AmoledBlack),
        contentPadding = PaddingValues(
            horizontal = horizontalInset,
            vertical = if (isTv) 20.dp else 16.dp
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header + Quick Addons Shortcut
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "Your Library",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Favorites, watchlist, local videos & custom streams",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                OutlinedButton(
                    onClick = onOpenAddonsManager,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.tvFocusRing(RoundedCornerShape(12.dp))
                ) {
                    Icon(Icons.Default.Extension, contentDescription = null, tint = SoftViolet, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("$activeAddonsCount Addons", color = SoftViolet)
                }
            }
        }

        // Local Device Video Player
        item {
            Button(
                onClick = {
                    try {
                        videoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                        )
                    } catch (_: ActivityNotFoundException) {
                        try {
                            fallbackVideoPicker.launch(arrayOf("video/*"))
                        } catch (_: ActivityNotFoundException) {
                            Toast.makeText(
                                context,
                                "No file picker available on this TV device. Paste a Stream URL below.",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet, contentColor = Color.White),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .tvFocusRing(RoundedCornerShape(16.dp))
                    .testTag("play_local_video_button")
            ) {
                Icon(Icons.Default.FolderOpen, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Play Local Video From Device", fontWeight = FontWeight.Bold)
            }
        }

        // Favorites & Watchlist Tabs
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val favSelected = selectedTab == LibraryCollectionTab.FAVORITES
                FilterChip(
                    selected = favSelected,
                    onClick = { selectedTab = LibraryCollectionTab.FAVORITES },
                    leadingIcon = {
                        Icon(Icons.Default.Favorite, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    label = { Text("Favorites ($favoriteCount)") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = ElectricViolet,
                        selectedLabelColor = Color.White,
                        selectedLeadingIconColor = Color.White,
                        containerColor = AmoledSurface,
                        labelColor = TextSecondary
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = favSelected,
                        borderColor = AmoledCardBorder
                    ),
                    modifier = Modifier.tvFocusRing(RoundedCornerShape(10.dp))
                )

                val watchSelected = selectedTab == LibraryCollectionTab.WATCHLIST
                FilterChip(
                    selected = watchSelected,
                    onClick = { selectedTab = LibraryCollectionTab.WATCHLIST },
                    leadingIcon = {
                        Icon(Icons.Default.Bookmark, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    label = { Text("Watchlist ($watchlistCount)") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = ElectricViolet,
                        selectedLabelColor = Color.White,
                        selectedLeadingIconColor = Color.White,
                        containerColor = AmoledSurface,
                        labelColor = TextSecondary
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = watchSelected,
                        borderColor = AmoledCardBorder
                    ),
                    modifier = Modifier.tvFocusRing(RoundedCornerShape(10.dp))
                )
            }
        }

        if (selectedTab == LibraryCollectionTab.FAVORITES) {
            when (favoritesState) {
                is UiState.Loading -> item {
                    Box(modifier = Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = ElectricViolet)
                    }
                }
                is UiState.Error -> item {
                    Text(favoritesState.message, color = LiveCrimson, style = MaterialTheme.typography.bodySmall)
                }
                is UiState.Success -> {
                    if (favoritesState.data.isEmpty()) {
                        item {
                            EmptyLibraryCard(
                                icon = Icons.Default.Favorite,
                                message = "No favorites yet. Tap the heart button on any title to pin it here locally."
                            )
                        }
                    } else {
                        items(favoritesState.data, key = { "fav_${it.mediaId}" }) { fav ->
                            SavedLibraryItemCard(
                                title = fav.title,
                                subtitle = "${MediaCategory.fromRaw(fav.category).label} • ${fav.subtitle}".trimEnd(' ', '•'),
                                posterUrl = fav.posterUrl,
                                hasDirectStream = fav.streamUrl.isNotBlank(),
                                fallbackIcon = Icons.Default.Favorite,
                                iconTint = AmberCoral,
                                onOpen = { onOpenFavoriteItem(fav) },
                                onRemove = { onRemoveFavoriteItem(fav) }
                            )
                        }
                    }
                }
            }
        } else {
            when (watchlistState) {
                is UiState.Loading -> item {
                    Box(modifier = Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = ElectricViolet)
                    }
                }
                is UiState.Error -> item {
                    Text(watchlistState.message, color = LiveCrimson, style = MaterialTheme.typography.bodySmall)
                }
                is UiState.Success -> {
                    if (watchlistState.data.isEmpty()) {
                        item {
                            EmptyLibraryCard(
                                icon = Icons.Default.Bookmark,
                                message = "Your watchlist is empty. Bookmark titles from Discover to save them here."
                            )
                        }
                    } else {
                        items(watchlistState.data, key = { "wl_${it.mediaId}" }) { item ->
                            SavedLibraryItemCard(
                                title = item.title,
                                subtitle = "${MediaCategory.fromRaw(item.category).label} • ${item.subtitle}".trimEnd(' ', '•'),
                                posterUrl = item.posterUrl,
                                hasDirectStream = item.streamUrl.isNotBlank(),
                                fallbackIcon = Icons.Default.Bookmark,
                                iconTint = ElectricViolet,
                                onOpen = { onOpenWatchlistItem(item) },
                                onRemove = { onRemoveWatchlistItem(item) }
                            )
                        }
                    }
                }
            }
        }

        // Play or Save Direct Stream / Torrent / HTML Stream
        item {
            Surface(
                color = AmoledSurface,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, AmoledCardBorder, RoundedCornerShape(18.dp))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Play or Save Stream, Torrent, or HTML",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(LibrarySourceMode.entries) { mode ->
                            val selected = selectedMode == mode
                            FilterChip(
                                selected = selected,
                                onClick = { selectedMode = mode },
                                label = { Text(mode.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ElectricViolet,
                                    selectedLabelColor = Color.White,
                                    containerColor = AmoledElevated,
                                    labelColor = TextSecondary
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = selected,
                                    borderColor = AmoledCardBorder
                                ),
                                modifier = Modifier.tvFocusRing(RoundedCornerShape(10.dp))
                            )
                        }
                    }

                    OutlinedTextField(
                        value = streamName,
                        onValueChange = { streamName = it },
                        label = { Text("Title / Label") },
                        placeholder = {
                            Text(
                                when (selectedMode) {
                                    LibrarySourceMode.DIRECT -> "e.g. Home Media Stream"
                                    LibrarySourceMode.TORRENT -> "e.g. Open Source Film"
                                    LibrarySourceMode.HTML -> "e.g. Web Embed Player"
                                }
                            )
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ElectricViolet,
                            unfocusedBorderColor = AmoledCardBorder
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = streamUrl,
                        onValueChange = { streamUrl = it },
                        label = {
                            Text(
                                when (selectedMode) {
                                    LibrarySourceMode.DIRECT -> "Stream URL (MP4 / M3U8)"
                                    LibrarySourceMode.TORRENT -> "Magnet URI or .torrent URL"
                                    LibrarySourceMode.HTML -> "Web Page URL or HTML5 / <iframe> code"
                                }
                            )
                        },
                        placeholder = {
                            Text(
                                when (selectedMode) {
                                    LibrarySourceMode.DIRECT -> "https://.../stream.m3u8"
                                    LibrarySourceMode.TORRENT -> "magnet:?xt=urn:btih:... or https://.../file.torrent"
                                    LibrarySourceMode.HTML -> "https://... or <video src='...' controls></video>"
                                }
                            )
                        },
                        singleLine = selectedMode != LibrarySourceMode.HTML,
                        maxLines = if (selectedMode == LibrarySourceMode.HTML) 4 else 1,
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ElectricViolet,
                            unfocusedBorderColor = AmoledCardBorder
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("library_source_url_input")
                    )

                    if (selectedMode == LibrarySourceMode.TORRENT) {
                        OutlinedButton(
                            onClick = {
                                try {
                                    torrentFilePicker.launch(arrayOf("application/x-bittorrent", "*/*"))
                                } catch (_: ActivityNotFoundException) {
                                    Toast.makeText(
                                        context,
                                        "No file picker on this TV. Paste a magnet:? or .torrent URL above.",
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                                .tvFocusRing(RoundedCornerShape(12.dp))
                                .testTag("pick_torrent_file_button")
                        ) {
                            Icon(Icons.Default.FileOpen, contentDescription = null, tint = AmberCoral)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Pick Local .torrent File", color = Color.White)
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                val fallbackTitle = when (selectedMode) {
                                    LibrarySourceMode.DIRECT -> "Custom Stream"
                                    LibrarySourceMode.TORRENT -> "Saved Torrent"
                                    LibrarySourceMode.HTML -> "Saved HTML Stream"
                                }
                                onSaveSource(streamName.ifBlank { fallbackTitle }, selectedMode.type, streamUrl)
                                streamName = ""
                                streamUrl = ""
                            },
                            enabled = streamUrl.isNotBlank(),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .tvFocusRing(RoundedCornerShape(12.dp))
                        ) {
                            Text("Save", color = SoftViolet)
                        }
                        Button(
                            onClick = {
                                when (selectedMode) {
                                    LibrarySourceMode.DIRECT -> onPlayDirectUrl(streamName.ifBlank { "Direct Stream" }, streamUrl, false)
                                    LibrarySourceMode.TORRENT -> onPlayTorrentUrl(streamName.ifBlank { "Torrent Stream" }, streamUrl)
                                    LibrarySourceMode.HTML -> onPlayHtmlStream(streamName.ifBlank { "HTML5 Stream" }, streamUrl)
                                }
                            },
                            enabled = streamUrl.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet, contentColor = Color.White),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1.3f)
                                .height(48.dp)
                                .tvFocusRing(RoundedCornerShape(12.dp))
                                .testTag("library_play_source_button")
                        ) {
                            val actionText = when (selectedMode) {
                                LibrarySourceMode.DIRECT -> "Play"
                                LibrarySourceMode.TORRENT -> "Stream"
                                LibrarySourceMode.HTML -> "Open HTML5"
                            }
                            Text(actionText, fontWeight = FontWeight.Bold)
                        }
                        if (selectedMode == LibrarySourceMode.DIRECT) {
                            OutlinedButton(
                                onClick = {
                                    onPlayDirectUrl(streamName.ifBlank { "Direct Stream" }, streamUrl, true)
                                },
                                enabled = streamUrl.isNotBlank(),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .tvFocusRing(RoundedCornerShape(12.dp))
                            ) {
                                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "External player", tint = SoftViolet)
                            }
                        }
                    }
                }
            }
        }

        // Saved Custom Sources
        item {
            Text(
                text = "Saved Stream Sources",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        if (customSources.isEmpty()) {
            item {
                Text(
                    text = "No custom M3U playlists, direct streams, torrents, or HTML embeds saved yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
        } else {
            items(customSources, key = { it.id }) { src ->
                val type = SourceType.fromRaw(src.sourceType)
                val leadingIcon = when (type) {
                    SourceType.TORRENT_SOURCE -> Icons.Default.CloudDownload
                    SourceType.HTML_STREAM -> Icons.Default.Language
                    else -> Icons.Default.Link
                }
                val iconTint = when (type) {
                    SourceType.TORRENT_SOURCE -> AmberCoral
                    SourceType.HTML_STREAM -> WarmAmber
                    else -> SoftViolet
                }
                Surface(
                    color = AmoledSurface,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, AmoledCardBorder, RoundedCornerShape(14.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(leadingIcon, contentDescription = null, tint = iconTint)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(src.name, style = MaterialTheme.typography.titleSmall, color = Color.White)
                            Text(
                                text = "${type.label} • ${src.url.take(48)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (type == SourceType.DIRECT_STREAM ||
                            type == SourceType.TORRENT_SOURCE ||
                            type == SourceType.HTML_STREAM
                        ) {
                            IconButton(
                                onClick = {
                                    when (type) {
                                        SourceType.TORRENT_SOURCE -> onPlayTorrentUrl(src.name, src.url)
                                        SourceType.HTML_STREAM -> onPlayHtmlStream(src.name, src.url)
                                        else -> onPlayDirectUrl(src.name, src.url, false)
                                    }
                                },
                                modifier = Modifier.tvFocusRing(CircleShape)
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = "Play", tint = ElectricViolet)
                            }
                        }
                        IconButton(
                            onClick = { onDeleteSource(src) },
                            modifier = Modifier.tvFocusRing(CircleShape)
                        ) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = "Delete", tint = TextSecondary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyLibraryCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    message: String
) {
    Surface(
        color = AmoledSurface,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, AmoledCardBorder, RoundedCornerShape(14.dp))
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = TextSecondary)
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        }
    }
}

@Composable
private fun SavedLibraryItemCard(
    title: String,
    subtitle: String,
    posterUrl: String,
    hasDirectStream: Boolean,
    fallbackIcon: androidx.compose.ui.graphics.vector.ImageVector,
    iconTint: Color,
    onOpen: () -> Unit,
    onRemove: () -> Unit
) {
    Surface(
        color = AmoledSurface,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .border(1.dp, AmoledCardBorder, RoundedCornerShape(14.dp))
            .tvFocusRing(RoundedCornerShape(14.dp))
            .clickable { onOpen() }
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(AmoledElevated),
                contentAlignment = Alignment.Center
            ) {
                if (posterUrl.isNotBlank()) {
                    AsyncImage(
                        model = posterUrl,
                        contentDescription = title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(fallbackIcon, contentDescription = null, tint = iconTint)
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (hasDirectStream) {
                IconButton(
                    onClick = onOpen,
                    modifier = Modifier.tvFocusRing(CircleShape)
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = "Open", tint = ElectricViolet)
                }
            }
            IconButton(
                onClick = onRemove,
                modifier = Modifier.tvFocusRing(CircleShape)
            ) {
                Icon(Icons.Default.DeleteOutline, contentDescription = "Remove", tint = TextSecondary)
            }
        }
    }
}
