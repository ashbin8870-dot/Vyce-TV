package com.example.ui.screens

import android.content.ActivityNotFoundException
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Extension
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.MediaCategory
import com.example.data.model.MediaSourceConfig
import com.example.data.model.SourceType
import com.example.data.model.UiState
import com.example.data.model.WatchlistItem
import com.example.data.remote.CuratedCatalog
import com.example.data.remote.StremioManifest
import com.example.ui.theme.AmberCoral
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.LiveCrimson
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianCardBorder
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarmAmber
import com.example.ui.tv.rememberIsTvDevice
import com.example.ui.tv.tvFocusRing

private enum class LibrarySourceMode(val label: String, val type: SourceType) {
    DIRECT("Direct Stream", SourceType.DIRECT_STREAM),
    TORRENT("Torrent / Magnet", SourceType.TORRENT_SOURCE),
    HTML("HTML5 / Embed", SourceType.HTML_STREAM)
}

@Composable
fun LibraryScreen(
    userDisplayName: String,
    userEmail: String,
    userPhotoUrl: String?,
    watchlistState: UiState<List<WatchlistItem>>,
    sourcesState: UiState<List<MediaSourceConfig>>,
    stremioAddons: List<StremioManifest>,
    isInstallingAddon: Boolean,
    torrentServerUrl: String,
    onPlayLocalVideo: (Uri) -> Unit,
    onPlayTorrentBytes: (title: String, bytes: ByteArray) -> Unit,
    onPlayWatchlistItem: (WatchlistItem) -> Unit,
    onRemoveWatchlistItem: (WatchlistItem) -> Unit,
    onInstallStremioAddon: (manifestUrl: String) -> Unit,
    onSaveSource: (name: String, type: SourceType, url: String) -> Unit,
    onDeleteSource: (MediaSourceConfig) -> Unit,
    onPlayDirectUrl: (title: String, url: String) -> Unit,
    onPlayTorrentUrl: (title: String, url: String) -> Unit,
    onPlayHtmlStream: (title: String, htmlOrUrl: String) -> Unit,
    onUpdateTorrentServerUrl: (String) -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isTv = rememberIsTvDevice()
    val horizontalInset = if (isTv) 32.dp else 16.dp

    var streamName by remember { mutableStateOf("") }
    var streamUrl by remember { mutableStateOf("") }
    var selectedMode by remember { mutableStateOf(LibrarySourceMode.DIRECT) }
    var addonUrlInput by remember { mutableStateOf("") }
    var torrentServerDraft by remember(torrentServerUrl) { mutableStateOf(torrentServerUrl) }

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

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg),
        contentPadding = PaddingValues(
            horizontal = horizontalInset,
            vertical = if (isTv) 20.dp else 16.dp
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Account Profile Card
        item {
            Surface(
                color = ObsidianSurface,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, ObsidianCardBorder, RoundedCornerShape(20.dp))
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!userPhotoUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = userPhotoUrl,
                            contentDescription = "Profile photo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(52.dp).clip(CircleShape)
                        )
                    } else {
                        Image(
                            painter = painterResource(id = R.drawable.img_vysetv_logo),
                            contentDescription = "Profile",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(52.dp).clip(CircleShape)
                        )
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = userDisplayName.ifBlank { "VyseTV Member" },
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (userEmail.isNotBlank()) {
                            Text(
                                text = userEmail,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = onSignOut,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier
                            .tvFocusRing(RoundedCornerShape(12.dp))
                            .testTag("sign_out_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, tint = LiveCrimson, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Sign Out", color = LiveCrimson, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        // Local Device Video Player (Zero-permission Android Photo Picker with OpenDocument TV fallback)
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
                colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = ObsidianBg),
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

        // Stremio Addons Manager
        item {
            Surface(
                color = ObsidianSurface,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, ObsidianCardBorder, RoundedCornerShape(18.dp))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Extension, contentDescription = null, tint = ElectricCyan)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Stremio Addons (${stremioAddons.size} active)",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Text(
                        text = "Install any Stremio addon by manifest URL (https://.../manifest.json or stremio://...)",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(CuratedCatalog.presetStremioAddons) { (label, url) ->
                            OutlinedButton(
                                onClick = { onInstallStremioAddon(url) },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.tvFocusRing(RoundedCornerShape(10.dp))
                            ) {
                                Text(label, color = ElectricCyan, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = addonUrlInput,
                            onValueChange = { addonUrlInput = it },
                            placeholder = { Text("https://addon.example/manifest.json") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = ElectricCyan,
                                unfocusedBorderColor = ObsidianCardBorder
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("stremio_addon_url_input")
                        )
                        Button(
                            onClick = {
                                onInstallStremioAddon(addonUrlInput)
                                addonUrlInput = ""
                            },
                            enabled = !isInstallingAddon && addonUrlInput.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = ObsidianBg),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .height(54.dp)
                                .tvFocusRing(RoundedCornerShape(12.dp))
                                .testTag("install_stremio_addon_button")
                        ) {
                            if (isInstallingAddon) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), color = ObsidianBg, strokeWidth = 2.dp)
                            } else {
                                Text("Install", fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    stremioAddons.forEach { addon ->
                        Surface(
                            color = ObsidianElevated,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, ObsidianCardBorder, RoundedCornerShape(10.dp))
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = "${addon.name} v${addon.version}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = Color.White
                                )
                                Text(
                                    text = "Resources: ${addon.resources.joinToString { it.name }} • Catalogs: ${addon.catalogs.size}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ElectricCyan
                                )
                            }
                        }
                    }
                }
            }
        }

        // Quick Add Direct Stream / Torrent / HTML Stream
        item {
            Surface(
                color = ObsidianSurface,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, ObsidianCardBorder, RoundedCornerShape(18.dp))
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
                                    selectedContainerColor = ElectricCyan,
                                    selectedLabelColor = ObsidianBg,
                                    containerColor = ObsidianElevated,
                                    labelColor = TextSecondary
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = selected,
                                    borderColor = ObsidianCardBorder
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
                                    LibrarySourceMode.DIRECT -> "e.g. Home Jellyfin Movie"
                                    LibrarySourceMode.TORRENT -> "e.g. Open Source Linux ISO / Film"
                                    LibrarySourceMode.HTML -> "e.g. Web Embed Player"
                                }
                            )
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ElectricCyan,
                            unfocusedBorderColor = ObsidianCardBorder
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
                            focusedBorderColor = ElectricCyan,
                            unfocusedBorderColor = ObsidianCardBorder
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

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = torrentServerDraft,
                                onValueChange = { torrentServerDraft = it },
                                label = { Text("Optional TorrServer / Stremio Server URL") },
                                placeholder = { Text("http://192.168.1.50:8090") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedButton(
                                onClick = { onUpdateTorrentServerUrl(torrentServerDraft) },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .height(52.dp)
                                    .tvFocusRing(RoundedCornerShape(12.dp))
                            ) {
                                Text("Apply", color = ElectricCyan)
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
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
                            Text("Save Source", color = ElectricCyan)
                        }
                        Button(
                            onClick = {
                                when (selectedMode) {
                                    LibrarySourceMode.DIRECT -> onPlayDirectUrl(streamName.ifBlank { "Direct Stream" }, streamUrl)
                                    LibrarySourceMode.TORRENT -> onPlayTorrentUrl(streamName.ifBlank { "Torrent Stream" }, streamUrl)
                                    LibrarySourceMode.HTML -> onPlayHtmlStream(streamName.ifBlank { "HTML5 Stream" }, streamUrl)
                                }
                            },
                            enabled = streamUrl.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = ObsidianBg),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .tvFocusRing(RoundedCornerShape(12.dp))
                                .testTag("library_play_source_button")
                        ) {
                            val actionText = when (selectedMode) {
                                LibrarySourceMode.DIRECT -> "Play URL"
                                LibrarySourceMode.TORRENT -> "Stream Torrent"
                                LibrarySourceMode.HTML -> "Open HTML5"
                            }
                            Text(actionText, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Synced Watchlist Section
        item {
            Text(
                text = "Synced Watchlist",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        when (watchlistState) {
            is UiState.Loading -> item {
                Box(modifier = Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = ElectricCyan)
                }
            }
            is UiState.Error -> item {
                Text(watchlistState.message, color = LiveCrimson, style = MaterialTheme.typography.bodySmall)
            }
            is UiState.Success -> {
                if (watchlistState.data.isEmpty()) {
                    item {
                        Surface(
                            color = ObsidianSurface,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, ObsidianCardBorder, RoundedCornerShape(14.dp))
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Bookmark, contentDescription = null, tint = TextSecondary)
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = "Your watchlist is empty. Bookmark titles from Discover to sync them here.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        }
                    }
                } else {
                    items(watchlistState.data, key = { it.mediaId }) { item ->
                        Surface(
                            color = ObsidianSurface,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .border(1.dp, ObsidianCardBorder, RoundedCornerShape(14.dp))
                                .tvFocusRing(RoundedCornerShape(14.dp))
                                .clickable { onPlayWatchlistItem(item) }
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(ObsidianElevated),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (item.posterUrl.isNotBlank()) {
                                        AsyncImage(
                                            model = item.posterUrl,
                                            contentDescription = item.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Icon(Icons.Default.Bookmark, contentDescription = null, tint = ElectricCyan)
                                    }
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${MediaCategory.fromRaw(item.category).label} • ${item.subtitle}".trimEnd(' ', '•'),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (item.streamUrl.isNotBlank()) {
                                    IconButton(
                                        onClick = { onPlayWatchlistItem(item) },
                                        modifier = Modifier.tvFocusRing(CircleShape)
                                    ) {
                                        Icon(Icons.Default.PlayArrow, contentDescription = "Play", tint = ElectricCyan)
                                    }
                                }
                                IconButton(
                                    onClick = { onRemoveWatchlistItem(item) },
                                    modifier = Modifier.tvFocusRing(CircleShape)
                                ) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = "Remove", tint = TextSecondary)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Saved Sources Section
        item {
            Text(
                text = "Saved Stream Sources & Addons",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        when (sourcesState) {
            is UiState.Loading -> {}
            is UiState.Error -> item {
                Text(sourcesState.message, color = LiveCrimson, style = MaterialTheme.typography.bodySmall)
            }
            is UiState.Success -> {
                if (sourcesState.data.isEmpty()) {
                    item {
                        Text(
                            text = "No custom M3U playlists, Stremio addons, torrents, or HTML streams saved yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                } else {
                    items(sourcesState.data, key = { it.id }) { src ->
                        val type = SourceType.fromRaw(src.sourceType)
                        val leadingIcon = when (type) {
                            SourceType.STREMIO_ADDON -> Icons.Default.Extension
                            SourceType.TORRENT_SOURCE -> Icons.Default.CloudDownload
                            SourceType.HTML_STREAM -> Icons.Default.Language
                            else -> Icons.Default.Link
                        }
                        val iconTint = when (type) {
                            SourceType.TORRENT_SOURCE -> AmberCoral
                            SourceType.HTML_STREAM -> WarmAmber
                            else -> ElectricCyan
                        }
                        Surface(
                            color = ObsidianSurface,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, ObsidianCardBorder, RoundedCornerShape(14.dp))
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
                                                else -> onPlayDirectUrl(src.name, src.url)
                                            }
                                        },
                                        modifier = Modifier.tvFocusRing(CircleShape)
                                    ) {
                                        Icon(Icons.Default.PlayArrow, contentDescription = "Play", tint = ElectricCyan)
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
    }
}
