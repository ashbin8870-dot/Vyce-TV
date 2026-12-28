package com.cinedrop.app.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.cinedrop.app.data.model.MediaItemUi
import com.cinedrop.app.data.model.StreamKind
import com.cinedrop.app.data.model.StreamOption
import com.cinedrop.app.data.model.StremioMetaDetails
import com.cinedrop.app.data.model.StremioSubtitleTrack
import com.cinedrop.app.data.model.StremioVideoItem
import com.cinedrop.app.data.model.UiState
import com.cinedrop.app.data.remote.StremioAddonStreamResult
import com.cinedrop.app.data.remote.WatchNowBehavior
import com.cinedrop.app.ui.theme.AmberCoral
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
import com.cinedrop.app.ui.tv.tvFocusableCard
import kotlinx.coroutines.launch

@kotlin.OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun MediaDetailSheet(
    item: MediaItemUi,
    metaState: UiState<StremioMetaDetails?>,
    selectedEpisodeId: String?,
    streamsState: UiState<List<StreamOption>>,
    addonResults: List<StremioAddonStreamResult>,
    subtitles: List<StremioSubtitleTrack>,
    isSavedInWatchlist: Boolean,
    isFavorite: Boolean,
    resumePositionMs: Long,
    watchNowBehavior: WatchNowBehavior = WatchNowBehavior.ASK,
    cloudPartyEnabled: Boolean = false,
    onDismiss: () -> Unit,
    onAutoPlay: (Long) -> Unit,
    onPlayExternal: () -> Unit,
    onChangeWatchNowBehavior: (WatchNowBehavior) -> Unit = {},
    onSelectEpisode: (StremioVideoItem) -> Unit,
    onSelectStreamOption: (StreamOption, Boolean) -> Unit,
    onToggleWatchlist: () -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenAddonImport: () -> Unit,
    onHostParty: () -> Unit
) {
    val isTv = rememberIsTvDevice()
    val primaryFocusRequester = remember { FocusRequester() }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val coroutineScope = rememberCoroutineScope()
    val streamsBringIntoView = remember { BringIntoViewRequester() }
    var selectedAddonFilter by remember(item.id, selectedEpisodeId) { mutableStateOf<String?>(null) }
    var showWatchModeDialog by remember(item.id) { mutableStateOf(false) }
    var highlightManualStreams by remember(item.id) { mutableStateOf(false) }

    val metaDetails = (metaState as? UiState.Success)?.data
    val displayTitle = metaDetails?.name?.ifBlank { item.title } ?: item.title
    val displayBanner = metaDetails?.bannerUrl?.ifBlank { item.bannerUrl } ?: item.bannerUrl
    val displayPoster = metaDetails?.posterUrl?.ifBlank { item.posterUrl } ?: item.posterUrl
    val displayYear = metaDetails?.year?.ifBlank { item.year } ?: item.year
    val displayRuntime = metaDetails?.runtime?.ifBlank { item.durationLabel } ?: item.durationLabel
    val displayRating = metaDetails?.rating?.ifBlank { item.rating } ?: item.rating
    val displayGenres = metaDetails?.genres?.ifEmpty { item.genres } ?: item.genres
    val displayDescription = metaDetails?.description?.ifBlank { item.description } ?: item.description
    val videos = metaDetails?.videos.orEmpty()

    val resolvedStreams = (streamsState as? UiState.Success)?.data.orEmpty()
    val isResolvingStreams = streamsState is UiState.Loading || metaState is UiState.Loading

    val triggerManualSelect: () -> Unit = {
        highlightManualStreams = true
        coroutineScope.launch {
            runCatching { streamsBringIntoView.bringIntoView() }
        }
    }

    val seasons = remember(videos) {
        videos.mapNotNull { it.season }.distinct().sorted()
    }
    var selectedSeason by remember(item.id, seasons) {
        val epSeason = videos.firstOrNull { it.id == selectedEpisodeId }?.season
        mutableStateOf(epSeason ?: seasons.firstOrNull { it > 0 } ?: seasons.firstOrNull())
    }
    val visibleVideos = remember(videos, selectedSeason) {
        if (selectedSeason == null) videos else videos.filter { it.season == selectedSeason }
    }

    LaunchedEffect(item.id, isTv) {
        if (isTv) {
            runCatching { primaryFocusRequester.requestFocus() }
        }
    }

    if (showWatchModeDialog) {
        AlertDialog(
            onDismissRequest = { showWatchModeDialog = false },
            containerColor = AmoledSurface,
            titleContentColor = Color.White,
            textContentColor = TextSecondary,
            title = { Text("Watch Now • Playback Mode", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Choose how to play \"$displayTitle\":",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Surface(
                        color = AmoledElevated,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, ElectricViolet.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
                            .tvFocusableCard(
                                shape = RoundedCornerShape(14.dp),
                                onClick = {
                                    showWatchModeDialog = false
                                    onAutoPlay(resumePositionMs)
                                }
                            )
                            .testTag("watch_now_dialog_auto")
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Auto Play (Best Source)", style = MaterialTheme.typography.titleSmall, color = Color.White, fontWeight = FontWeight.Bold)
                            val topHint = resolvedStreams.firstOrNull()?.let {
                                "Top source: ${it.addonName.ifBlank { it.title }} • automatic fallback"
                            } ?: if (isResolvingStreams) {
                                "Resolves addons automatically and starts fastest stream"
                            } else {
                                "Automatically picks fastest playable stream with fallback"
                            }
                            Text(topHint, style = MaterialTheme.typography.bodySmall, color = SoftViolet)
                        }
                    }
                    Surface(
                        color = AmoledElevated,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, AmoledCardBorder, RoundedCornerShape(14.dp))
                            .tvFocusableCard(
                                shape = RoundedCornerShape(14.dp),
                                onClick = {
                                    showWatchModeDialog = false
                                    triggerManualSelect()
                                }
                            )
                            .testTag("watch_now_dialog_manual")
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Manual Play (Pick Source)", style = MaterialTheme.typography.titleSmall, color = Color.White, fontWeight = FontWeight.Bold)
                            Text(
                                text = if (resolvedStreams.isNotEmpty()) {
                                    "Choose manually from ${resolvedStreams.size} stream source${if (resolvedStreams.size == 1) "" else "s"}"
                                } else {
                                    "Scroll to Available Streams and pick a source manually"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                    Surface(
                        color = AmoledElevated,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, AmoledCardBorder, RoundedCornerShape(14.dp))
                            .clickable {
                                showWatchModeDialog = false
                                onPlayExternal()
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, tint = SoftViolet, modifier = Modifier.size(18.dp))
                            Text("Open in External Player", style = MaterialTheme.typography.labelLarge, color = SoftViolet)
                        }
                    }
                    Text("Default preference:", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        WatchNowBehavior.entries.forEach { mode ->
                            val selected = watchNowBehavior == mode
                            FilterChip(
                                selected = selected,
                                onClick = { onChangeWatchNowBehavior(mode) },
                                label = { Text(mode.label, style = MaterialTheme.typography.labelSmall) },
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
                                )
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showWatchModeDialog = false }) {
                    Text("Close", color = TextSecondary)
                }
            }
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = AmoledSurface,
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
                if (displayBanner.isNotBlank() || displayPoster.isNotBlank()) {
                    AsyncImage(
                        model = displayBanner.ifBlank { displayPoster },
                        contentDescription = displayTitle,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxWidth().height(210.dp)
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(210.dp)
                            .background(AmoledElevated)
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, AmoledSurface)
                            )
                        )
                )

                Surface(
                    color = ElectricViolet.copy(alpha = 0.24f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(16.dp)
                ) {
                    Text(
                        text = item.sourceLabel.ifBlank { item.category.label },
                        style = MaterialTheme.typography.labelSmall,
                        color = SoftViolet,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Column(modifier = Modifier.padding(horizontal = if (isTv) 32.dp else 20.dp)) {
                Text(
                    text = displayTitle,
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (displayYear.isNotBlank()) {
                        Text(displayYear, style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                    }
                    if (displayRuntime.isNotBlank()) {
                        Text(displayRuntime, style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                    }
                    if (displayRating.isNotBlank()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Star, contentDescription = null, tint = WarmAmber, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(displayRating, style = MaterialTheme.typography.labelMedium, color = WarmAmber)
                        }
                    }
                    if (subtitles.isNotEmpty()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.ClosedCaption, contentDescription = null, tint = SoftViolet, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(3.dp))
                            Text("${subtitles.size} subs", style = MaterialTheme.typography.labelSmall, color = SoftViolet)
                        }
                    }
                }

                if (displayGenres.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        displayGenres.forEach { genre ->
                            Surface(
                                color = AmoledElevated,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.border(1.dp, AmoledCardBorder, RoundedCornerShape(8.dp))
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
                    text = displayDescription,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (metaDetails?.cast?.isNotEmpty() == true) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Cast: ${metaDetails.cast.take(5).joinToString(", ")}",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }

                Spacer(modifier = Modifier.height(18.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            when (watchNowBehavior) {
                                WatchNowBehavior.ASK -> showWatchModeDialog = true
                                WatchNowBehavior.AUTO_PLAY -> onAutoPlay(resumePositionMs)
                                WatchNowBehavior.MANUAL_SELECT -> triggerManualSelect()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet, contentColor = Color.White),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .focusRequester(primaryFocusRequester)
                            .tvFocusRing(RoundedCornerShape(14.dp))
                            .testTag("detail_play_button")
                    ) {
                        val icon = when {
                            item.streamKind == StreamKind.TORRENT && item.infoHash.isNotBlank() -> Icons.Default.CloudDownload
                            item.streamKind == StreamKind.HTML_PAGE && item.streamUrl.isNotBlank() -> Icons.Default.Language
                            else -> Icons.Default.PlayArrow
                        }
                        Icon(icon, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        val label = when {
                            resumePositionMs > 5000L -> "Resume • Watch Now"
                            item.streamKind == StreamKind.TORRENT && item.infoHash.isNotBlank() -> "Watch Now (Torrent)"
                            item.streamKind == StreamKind.HTML_PAGE && item.streamUrl.isNotBlank() -> "Watch Now (HTML5)"
                            else -> "Watch Now"
                        }
                        Text(label, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = onPlayExternal,
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp),
                        modifier = Modifier
                            .height(50.dp)
                            .tvFocusRing(RoundedCornerShape(14.dp))
                            .testTag("detail_external_play_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "External player", tint = SoftViolet)
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { onAutoPlay(resumePositionMs) },
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .tvFocusRing(RoundedCornerShape(12.dp))
                            .testTag("detail_auto_play_button")
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, tint = SoftViolet, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (isResolvingStreams && resolvedStreams.isEmpty()) "Auto Play (Finding…)" else "Auto Play Best",
                            color = SoftViolet,
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    OutlinedButton(
                        onClick = triggerManualSelect,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .tvFocusRing(RoundedCornerShape(12.dp))
                            .testTag("detail_manual_play_button")
                    ) {
                        Icon(Icons.Default.Tune, contentDescription = null, tint = SoftViolet, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        val manualText = when {
                            resolvedStreams.isNotEmpty() -> "Manual (${resolvedStreams.size})"
                            isResolvingStreams -> "Manual (Loading…)"
                            else -> "Manual Sources"
                        }
                        Text(
                            text = manualText,
                            color = SoftViolet,
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onToggleFavorite,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .tvFocusRing(RoundedCornerShape(14.dp))
                            .testTag("detail_favorite_button")
                    ) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = null,
                            tint = if (isFavorite) AmberCoral else SoftViolet,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isFavorite) "Favorited" else "Favorite",
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    OutlinedButton(
                        onClick = onToggleWatchlist,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .tvFocusRing(RoundedCornerShape(14.dp))
                            .testTag("detail_watchlist_button")
                    ) {
                        Icon(
                            imageVector = if (isSavedInWatchlist) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                            contentDescription = null,
                            tint = ElectricViolet,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isSavedInWatchlist) "In Watchlist" else "Watchlist",
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                if (cloudPartyEnabled && item.streamUrl.isNotBlank() && item.streamKind == StreamKind.DIRECT_VIDEO) {
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = onHostParty,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                            .tvFocusRing(RoundedCornerShape(14.dp))
                            .testTag("detail_host_party_button")
                    ) {
                        Icon(Icons.Default.Groups, contentDescription = null, tint = SoftViolet, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Host Watch Party", color = MaterialTheme.colorScheme.onSurface)
                    }
                }

                // Season & Episode Navigation (for Series & Channel video lists)
                if (videos.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(20.dp))
                    Text(
                        text = if (seasons.isNotEmpty()) "Seasons & Episodes" else "Videos & Episodes",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    if (seasons.size > 1) {
                        Spacer(modifier = Modifier.height(8.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(seasons) { seasonNum ->
                                val selected = selectedSeason == seasonNum
                                FilterChip(
                                    selected = selected,
                                    onClick = { selectedSeason = seasonNum },
                                    label = {
                                        Text(if (seasonNum == 0) "Specials" else "Season $seasonNum")
                                    },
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
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(visibleVideos, key = { it.id }) { ep ->
                            val isSelected = ep.id == selectedEpisodeId
                            EpisodeCard(
                                video = ep,
                                selected = isSelected,
                                onClick = { onSelectEpisode(ep) }
                            )
                        }
                    }
                }

                // Stremio Addon Streams & Alternate Sources
                Spacer(modifier = Modifier.height(20.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .bringIntoViewRequester(streamsBringIntoView)
                        .then(
                            if (highlightManualStreams) {
                                Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(ElectricViolet.copy(alpha = 0.08f))
                                    .border(1.dp, ElectricViolet.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                                    .padding(10.dp)
                            } else {
                                Modifier
                            }
                        )
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Available Streams",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (highlightManualStreams) {
                                Surface(
                                    color = ElectricViolet.copy(alpha = 0.22f),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = "MANUAL PICK",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SoftViolet,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                            if (addonResults.isNotEmpty()) {
                                Text(
                                    text = "${addonResults.size} addon${if (addonResults.size == 1) "" else "s"} queried",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SoftViolet
                                )
                            }
                        }
                    }
                    if (highlightManualStreams) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Tap a stream card below to play it in-app or open externally.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))

                if (addonResults.size > 1) {
                    val allStreams = (streamsState as? UiState.Success)?.data.orEmpty()
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(bottom = 10.dp)
                    ) {
                        item {
                            val selected = selectedAddonFilter == null
                            FilterChip(
                                selected = selected,
                                onClick = { selectedAddonFilter = null },
                                label = { Text("All (${allStreams.size})") },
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
                        items(addonResults, key = { it.manifestUrl }) { res ->
                            val selected = selectedAddonFilter == res.addonName
                            FilterChip(
                                selected = selected,
                                onClick = { selectedAddonFilter = res.addonName },
                                label = {
                                    Text(
                                        if (res.errorMessage != null) "${res.addonName} (!)" else "${res.addonName} (${res.streams.size})"
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ElectricViolet,
                                    selectedLabelColor = Color.White,
                                    containerColor = AmoledElevated,
                                    labelColor = if (res.errorMessage != null) LiveCrimson else TextSecondary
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
                }

                when (streamsState) {
                    is UiState.Loading -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(vertical = 8.dp)
                        ) {
                            CircularProgressIndicator(color = ElectricViolet, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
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
                            color = LiveCrimson
                        )
                    }
                    is UiState.Success -> {
                        val filteredStreams = if (selectedAddonFilter == null) {
                            streamsState.data
                        } else {
                            streamsState.data.filter { it.addonName == selectedAddonFilter }
                        }
                        if (filteredStreams.isEmpty()) {
                            Surface(
                                color = AmoledElevated,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, AmoledCardBorder, RoundedCornerShape(14.dp))
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = if (addonResults.isEmpty()) {
                                            "No stream-capable Stremio addons returned streams for this title. Import a streaming addon in Addons to play from different sources."
                                        } else {
                                            "No streams matched from the selected addon(s)."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                    OutlinedButton(
                                        onClick = onOpenAddonImport,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.tvFocusRing(RoundedCornerShape(10.dp))
                                    ) {
                                        Icon(Icons.Default.Extension, contentDescription = null, tint = SoftViolet, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Import Stremio Addons", color = SoftViolet)
                                    }
                                }
                            }
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                filteredStreams.forEach { option ->
                                    StreamOptionCard(
                                        option = option,
                                        onPlayInApp = { onSelectStreamOption(option, false) },
                                        onPlayExternal = { onSelectStreamOption(option, true) }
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
private fun EpisodeCard(
    video: StremioVideoItem,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        color = if (selected) ElectricViolet.copy(alpha = 0.16f) else AmoledElevated,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .width(206.dp)
            .tvFocusableCard(
                shape = RoundedCornerShape(14.dp),
                unfocusedBorderColor = if (selected) ElectricViolet else AmoledCardBorder,
                onClick = onClick
            )
            .testTag("episode_card_${video.id}")
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(92.dp)
                    .background(Color.Black),
                contentAlignment = Alignment.Center
            ) {
                if (video.thumbnailUrl.isNotBlank()) {
                    AsyncImage(
                        model = video.thumbnailUrl,
                        contentDescription = video.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxWidth().height(92.dp)
                    )
                } else {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, tint = SoftViolet)
                }
                if (video.season != null && video.episode != null) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.78f),
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(6.dp)
                    ) {
                        Text(
                            text = "S${video.season} • E${video.episode}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selected) SoftViolet else Color.White,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            Column(modifier = Modifier.padding(10.dp)) {
                Text(
                    text = video.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val metaText = video.overview.ifBlank { video.released }
                if (metaText.isNotBlank()) {
                    Text(
                        text = metaText,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun StreamOptionCard(
    option: StreamOption,
    onPlayInApp: () -> Unit,
    onPlayExternal: () -> Unit
) {
    val badgeColor = when {
        option.isYoutube -> LiveCrimson
        option.kind == StreamKind.DIRECT_VIDEO -> ElectricViolet
        option.kind == StreamKind.TORRENT -> AmberCoral
        else -> WarmAmber
    }
    val badgeText = if (option.isYoutube) "YOUTUBE" else option.kind.badge
    val icon = when (option.kind) {
        StreamKind.DIRECT_VIDEO -> Icons.Default.PlayArrow
        StreamKind.TORRENT -> Icons.Default.CloudDownload
        StreamKind.HTML_PAGE -> Icons.Default.Language
    }

    Surface(
        color = AmoledElevated,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .tvFocusableCard(
                shape = RoundedCornerShape(14.dp),
                onClick = onPlayInApp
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (option.addonName.isNotBlank()) {
                        Surface(
                            color = ElectricViolet.copy(alpha = 0.22f),
                            shape = RoundedCornerShape(5.dp)
                        ) {
                            Text(
                                text = option.addonName,
                                style = MaterialTheme.typography.labelSmall,
                                color = SoftViolet,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Surface(
                        color = badgeColor.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(5.dp)
                    ) {
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall,
                            color = badgeColor,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    if (option.subtitles.isNotEmpty()) {
                        Icon(Icons.Default.ClosedCaption, contentDescription = "Subtitles included", tint = SoftViolet, modifier = Modifier.size(14.dp))
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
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
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(modifier = Modifier.width(6.dp))
            IconButton(
                onClick = onPlayExternal,
                modifier = Modifier.tvFocusRing(CircleShape)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                    contentDescription = "Play in external player",
                    tint = TextSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
