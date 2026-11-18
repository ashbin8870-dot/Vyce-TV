package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.model.MediaItemUi
import com.example.data.model.StreamKind
import com.example.data.model.StreamOption
import com.example.data.model.UiState
import com.example.ui.theme.AmberCoral
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianCardBorder
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarmAmber
import com.example.ui.tv.rememberIsTvDevice
import com.example.ui.tv.tvFocusRing
import com.example.ui.tv.tvFocusableCard

@kotlin.OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MediaDetailSheet(
    item: MediaItemUi,
    streamsState: UiState<List<StreamOption>>,
    isSavedInWatchlist: Boolean,
    resumePositionMs: Long,
    onDismiss: () -> Unit,
    onPlay: (Long) -> Unit,
    onSelectStreamOption: (StreamOption) -> Unit,
    onToggleWatchlist: () -> Unit,
    onHostParty: () -> Unit
) {
    val isTv = rememberIsTvDevice()
    val primaryFocusRequester = remember { FocusRequester() }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    LaunchedEffect(item.id, isTv) {
        if (isTv) {
            runCatching { primaryFocusRequester.requestFocus() }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ObsidianSurface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(bottom = 24.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
            ) {
                if (item.bannerUrl.isNotBlank() || item.posterUrl.isNotBlank()) {
                    AsyncImage(
                        model = item.bannerUrl.ifBlank { item.posterUrl },
                        contentDescription = item.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxWidth().height(210.dp)
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(210.dp)
                            .background(ObsidianElevated)
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, ObsidianSurface)
                            )
                        )
                )

                Surface(
                    color = ElectricCyan.copy(alpha = 0.2f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(16.dp)
                ) {
                    Text(
                        text = item.sourceLabel.ifBlank { item.category.label },
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricCyan,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Column(modifier = Modifier.padding(horizontal = if (isTv) 32.dp else 20.dp)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (item.year.isNotBlank()) {
                        Text(item.year, style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                    }
                    if (item.durationLabel.isNotBlank()) {
                        Text(item.durationLabel, style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                    }
                    if (item.rating.isNotBlank()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Star, contentDescription = null, tint = WarmAmber, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(item.rating, style = MaterialTheme.typography.labelMedium, color = WarmAmber)
                        }
                    }
                }

                if (item.genres.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        item.genres.forEach { genre ->
                            Surface(
                                color = ObsidianElevated,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.border(1.dp, ObsidianCardBorder, RoundedCornerShape(8.dp))
                            ) {
                                Text(
                                    text = genre,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = item.description,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(20.dp))

                val hasDirectPlayable = item.streamUrl.isNotBlank() || item.infoHash.isNotBlank()
                if (hasDirectPlayable) {
                    Button(
                        onClick = { onPlay(resumePositionMs) },
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = ObsidianBg),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .focusRequester(primaryFocusRequester)
                            .tvFocusRing(RoundedCornerShape(14.dp))
                            .testTag("detail_play_button")
                    ) {
                        val icon = when (item.streamKind) {
                            StreamKind.TORRENT -> Icons.Default.CloudDownload
                            StreamKind.HTML_PAGE -> Icons.Default.Language
                            StreamKind.DIRECT_VIDEO -> Icons.Default.PlayArrow
                        }
                        Icon(icon, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        val label = when {
                            item.streamKind == StreamKind.TORRENT -> "Stream Torrent"
                            item.streamKind == StreamKind.HTML_PAGE -> "Open HTML5 Stream"
                            resumePositionMs > 5000L -> "Resume Playback"
                            else -> "Watch Now"
                        }
                        Text(label, fontWeight = FontWeight.Bold)
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onToggleWatchlist,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .then(
                                if (!hasDirectPlayable) {
                                    Modifier.focusRequester(primaryFocusRequester)
                                } else {
                                    Modifier
                                }
                            )
                            .tvFocusRing(RoundedCornerShape(14.dp))
                            .testTag("detail_watchlist_button")
                    ) {
                        Icon(
                            imageVector = if (isSavedInWatchlist) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                            contentDescription = null,
                            tint = ElectricCyan,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isSavedInWatchlist) "Saved" else "Watchlist",
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    if (item.streamUrl.isNotBlank() && item.streamKind == StreamKind.DIRECT_VIDEO) {
                        OutlinedButton(
                            onClick = onHostParty,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .tvFocusRing(RoundedCornerShape(14.dp))
                                .testTag("detail_host_party_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Groups,
                                contentDescription = null,
                                tint = ElectricCyan,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Watch Party", color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }

                // Stremio Addon Streams & Alternate Sources
                Spacer(modifier = Modifier.height(18.dp))
                Text(
                    text = "Available Streams (Stremio & Direct)",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(modifier = Modifier.height(8.dp))

                when (streamsState) {
                    is UiState.Loading -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(vertical = 8.dp)
                        ) {
                            CircularProgressIndicator(color = ElectricCyan, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            Text(
                                text = "Querying installed Stremio addons…",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                    is UiState.Error -> {
                        Text(
                            text = streamsState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                    is UiState.Success -> {
                        if (streamsState.data.isEmpty()) {
                            Surface(
                                color = ObsidianElevated,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, ObsidianCardBorder, RoundedCornerShape(12.dp))
                            ) {
                                Text(
                                    text = "No streams returned by installed Stremio addons yet. Install a Stremio stream addon in Library or save this title to your Watchlist.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                streamsState.data.forEach { option ->
                                    StreamOptionCard(
                                        option = option,
                                        onClick = { onSelectStreamOption(option) }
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
private fun StreamOptionCard(
    option: StreamOption,
    onClick: () -> Unit
) {
    val badgeColor = when (option.kind) {
        StreamKind.DIRECT_VIDEO -> ElectricCyan
        StreamKind.TORRENT -> AmberCoral
        StreamKind.HTML_PAGE -> WarmAmber
    }
    val icon = when (option.kind) {
        StreamKind.DIRECT_VIDEO -> Icons.Default.PlayArrow
        StreamKind.TORRENT -> Icons.Default.CloudDownload
        StreamKind.HTML_PAGE -> Icons.Default.Language
    }

    Surface(
        color = ObsidianElevated,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .tvFocusableCard(
                shape = RoundedCornerShape(12.dp),
                onClick = onClick
            )
            .testTag("stream_option_${option.id}")
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = badgeColor, modifier = Modifier.size(22.dp))
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = option.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (option.description.isNotBlank()) {
                    Text(
                        text = option.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Surface(
                color = badgeColor.copy(alpha = 0.16f),
                shape = RoundedCornerShape(6.dp)
            ) {
                Text(
                    text = option.kind.badge,
                    style = MaterialTheme.typography.labelSmall,
                    color = badgeColor,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }
}
