package com.cinedrop.app.ui.screens

import android.content.ActivityNotFoundException
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import com.cinedrop.app.data.model.M3uChannel
import com.cinedrop.app.data.remote.CuratedCatalog
import com.cinedrop.app.ui.theme.ElectricCyan
import com.cinedrop.app.ui.theme.LiveCrimson
import com.cinedrop.app.ui.theme.ObsidianBg
import com.cinedrop.app.ui.theme.ObsidianCardBorder
import com.cinedrop.app.ui.theme.ObsidianElevated
import com.cinedrop.app.ui.theme.ObsidianSurface
import com.cinedrop.app.ui.theme.TextSecondary
import com.cinedrop.app.ui.tv.rememberIsTvDevice
import com.cinedrop.app.ui.tv.tvFocusRing
import com.cinedrop.app.ui.tv.tvFocusableCard

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiveTvScreen(
    channels: List<M3uChannel>,
    isImporting: Boolean,
    onPlayChannel: (M3uChannel) -> Unit,
    onImportM3uUrl: (name: String, url: String) -> Unit,
    onImportM3uContent: (name: String, rawText: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isTv = rememberIsTvDevice()
    val horizontalInset = if (isTv) 32.dp else 16.dp
    var selectedGroup by remember { mutableStateOf<String?>(null) }
    var showImportSheet by remember { mutableStateOf(false) }

    val groups = remember(channels) {
        listOf<String?>(null) + channels.map { it.group }.distinct()
    }
    val visibleChannels = remember(channels, selectedGroup) {
        if (selectedGroup == null) channels else channels.filter { it.group == selectedGroup }
    }

    val m3uFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val content = runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()
            if (!content.isNullOrBlank()) {
                onImportM3uContent("Local M3U", content)
                showImportSheet = false
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = horizontalInset, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "Live TV & Streams",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "${channels.size} live HLS & radio channels ready",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }

            Button(
                onClick = { showImportSheet = true },
                colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = ObsidianBg),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                modifier = Modifier
                    .tvFocusRing(RoundedCornerShape(12.dp))
                    .testTag("import_m3u_button")
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Import M3U", fontWeight = FontWeight.Bold)
            }
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = horizontalInset),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(groups) { group ->
                val selected = selectedGroup == group
                FilterChip(
                    selected = selected,
                    onClick = { selectedGroup = group },
                    label = { Text(group ?: "All Channels") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = ElectricCyan,
                        selectedLabelColor = ObsidianBg,
                        containerColor = ObsidianSurface,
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

        Spacer(modifier = Modifier.height(10.dp))

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = horizontalInset, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(visibleChannels, key = { it.id }) { channel ->
                LiveChannelCard(
                    channel = channel,
                    onClick = { onPlayChannel(channel) }
                )
            }
        }
    }

    if (showImportSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var playlistName by remember { mutableStateOf("") }
        var playlistUrl by remember { mutableStateOf("") }

        ModalBottomSheet(
            onDismissRequest = { showImportSheet = false },
            sheetState = sheetState,
            containerColor = ObsidianSurface,
            contentColor = MaterialTheme.colorScheme.onSurface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Import M3U / IPTV Playlist",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )

                Text(
                    text = "Quick Open-Access Playlists",
                    style = MaterialTheme.typography.labelLarge,
                    color = ElectricCyan
                )

                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(CuratedCatalog.presetM3uPlaylists) { (label, url) ->
                        OutlinedButton(
                            onClick = {
                                onImportM3uUrl(label, url)
                                showImportSheet = false
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.tvFocusRing(RoundedCornerShape(12.dp))
                        ) {
                            Text(label, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }

                OutlinedTextField(
                    value = playlistName,
                    onValueChange = { playlistName = it },
                    label = { Text("Playlist Name") },
                    placeholder = { Text("e.g. Science & Space TV") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ElectricCyan,
                        unfocusedBorderColor = ObsidianCardBorder
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("m3u_name_input")
                )

                OutlinedTextField(
                    value = playlistUrl,
                    onValueChange = { playlistUrl = it },
                    label = { Text("M3U / M3U8 URL") },
                    placeholder = { Text("https://example.com/playlist.m3u") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ElectricCyan,
                        unfocusedBorderColor = ObsidianCardBorder
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("m3u_url_input")
                )

                Button(
                    onClick = {
                        onImportM3uUrl(playlistName, playlistUrl)
                        showImportSheet = false
                    },
                    enabled = !isImporting && playlistUrl.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = ObsidianBg),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .tvFocusRing(RoundedCornerShape(14.dp))
                        .testTag("m3u_submit_button")
                ) {
                    if (isImporting) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), color = ObsidianBg)
                    } else {
                        Text("Import From URL", fontWeight = FontWeight.Bold)
                    }
                }

                OutlinedButton(
                    onClick = {
                        try {
                            m3uFilePicker.launch(arrayOf("*/*"))
                        } catch (_: ActivityNotFoundException) {
                            Toast.makeText(
                                context,
                                "No file manager available on this TV. Paste an M3U URL above.",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .tvFocusRing(RoundedCornerShape(14.dp))
                        .testTag("m3u_file_picker_button")
                ) {
                    Icon(Icons.Default.FileOpen, contentDescription = null, tint = ElectricCyan)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Pick Local .m3u File", color = MaterialTheme.colorScheme.onSurface)
                }

                Spacer(modifier = Modifier.height(10.dp))
            }
        }
    }
}

@Composable
private fun LiveChannelCard(
    channel: M3uChannel,
    onClick: () -> Unit
) {
    Surface(
        color = ObsidianSurface,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .tvFocusableCard(
                shape = RoundedCornerShape(16.dp),
                onClick = onClick
            )
            .testTag("channel_card_${channel.id}")
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(ObsidianElevated),
                contentAlignment = Alignment.Center
            ) {
                if (channel.logoUrl.isNotBlank()) {
                    AsyncImage(
                        model = channel.logoUrl,
                        contentDescription = channel.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = if (channel.group.contains("Radio", ignoreCase = true) ||
                            channel.group.contains("Music", ignoreCase = true)
                        ) Icons.Default.Radio else Icons.Default.LiveTv,
                        contentDescription = null,
                        tint = ElectricCyan
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(LiveCrimson)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = channel.group.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = LiveCrimson
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = channel.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = channel.sourceName,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Surface(
                color = ElectricCyan.copy(alpha = 0.16f),
                shape = CircleShape,
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = "Watch ${channel.name}",
                        tint = ElectricCyan
                    )
                }
            }
        }
    }
}
