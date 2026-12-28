package com.cinedrop.app.ui.player

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cinedrop.app.data.model.StreamKind
import com.cinedrop.app.data.remote.TorrentSessionStatus
import com.cinedrop.app.ui.theme.AmoledBlack
import com.cinedrop.app.ui.theme.AmoledCardBorder
import com.cinedrop.app.ui.theme.AmoledElevated
import com.cinedrop.app.ui.theme.AmoledSurface
import com.cinedrop.app.ui.theme.ElectricViolet
import com.cinedrop.app.ui.theme.SoftViolet
import com.cinedrop.app.ui.theme.TextSecondary
import com.cinedrop.app.ui.tv.rememberIsTvDevice
import com.cinedrop.app.ui.tv.tvFocusRing
import com.cinedrop.app.ui.viewmodel.PlaybackRequest

@Composable
fun PlayerScreen(
    request: PlaybackRequest,
    torrentStatus: TorrentSessionStatus,
    preferredSubtitleLang: String = "",
    cloudPartyEnabled: Boolean = false,
    onClose: () -> Unit,
    onSwitchHtmlToNative: (title: String, streamUrl: String) -> Unit,
    onOpenExternal: (PlaybackRequest) -> Unit,
    onTryNextStream: (() -> Unit)? = null,
    onNextEpisode: (() -> Unit)? = null,
    onHostWatchParty: (PlaybackRequest) -> Unit,
    onSaveProgress: (Long, Long) -> Unit
) {
    if (request.streamKind == StreamKind.HTML_PAGE) {
        HtmlStreamPlayerScreen(
            title = request.title,
            htmlOrUrl = request.streamUrl,
            httpHeaders = request.httpHeaders,
            onClose = onClose,
            onSwitchToNativePlayer = { extractedUrl ->
                onSwitchHtmlToNative(request.title, extractedUrl)
            }
        )
        return
    }

    val context = LocalContext.current
    val isTv = rememberIsTvDevice()
    var isFullscreen by remember(isTv) { mutableStateOf(isTv) }

    BackHandler {
        if (!isTv && isFullscreen) {
            isFullscreen = false
            context.findActivity()?.setLandscapeFullscreen(false)
        } else {
            onClose()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            context.findActivity()?.setLandscapeFullscreen(false)
        }
    }

    val nextEpCallback = if (request.nextEpisode != null && onNextEpisode != null) onNextEpisode else null
    val fallbackStreamLabel = remember(request.fallbackStreams) {
        request.fallbackStreams.firstOrNull()?.let { stream ->
            listOf(stream.addonName, stream.title).filter { it.isNotBlank() }.joinToString(" • ").ifBlank { "Next source" }
        }
    }
    val tryNextCallback = if (request.fallbackStreams.isNotEmpty() && onTryNextStream != null) onTryNextStream else null

    if (isTv) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(AmoledBlack)
        ) {
            VyseMediaPlayerSurface(
                streamUrl = request.streamUrl,
                title = request.title,
                isLive = request.isLive,
                initialPositionMs = request.initialPositionMs,
                httpHeaders = request.httpHeaders,
                subtitles = request.subtitles,
                preferredSubtitleLang = preferredSubtitleLang,
                isFullscreen = true,
                fallbackStreamLabel = fallbackStreamLabel,
                onToggleFullscreen = null,
                onOpenExternal = { onOpenExternal(request) },
                onTryNextStream = tryNextCallback,
                onNextEpisode = nextEpCallback,
                onProgressTick = onSaveProgress,
                modifier = Modifier.fillMaxSize()
            )

            if (request.streamKind == StreamKind.TORRENT && torrentStatus.active) {
                TorrentStatusBanner(
                    status = torrentStatus,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(horizontal = 32.dp, vertical = 20.dp)
                )
            }
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AmoledBlack)
            .let { if (!isFullscreen) it.statusBarsPadding().navigationBarsPadding() else it }
    ) {
        if (!isFullscreen) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier
                        .tvFocusRing()
                        .testTag("player_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = request.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = request.subtitle.ifBlank { request.category.label },
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                OutlinedButton(
                    onClick = { onOpenExternal(request) },
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier
                        .tvFocusRing(RoundedCornerShape(12.dp))
                        .testTag("player_top_external_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp), tint = SoftViolet)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("External", style = MaterialTheme.typography.labelLarge, color = SoftViolet)
                }
            }
        }

        VyseMediaPlayerSurface(
            streamUrl = request.streamUrl,
            title = request.title,
            isLive = request.isLive,
            initialPositionMs = request.initialPositionMs,
            httpHeaders = request.httpHeaders,
            subtitles = request.subtitles,
            preferredSubtitleLang = preferredSubtitleLang,
            isFullscreen = isFullscreen,
            fallbackStreamLabel = fallbackStreamLabel,
            onToggleFullscreen = {
                isFullscreen = !isFullscreen
                context.findActivity()?.setLandscapeFullscreen(isFullscreen)
            },
            onOpenExternal = { onOpenExternal(request) },
            onTryNextStream = tryNextCallback,
            onNextEpisode = nextEpCallback,
            onProgressTick = onSaveProgress,
            modifier = if (isFullscreen) {
                Modifier.fillMaxSize()
            } else {
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
            }
        )

        if (!isFullscreen) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (request.streamKind == StreamKind.TORRENT && torrentStatus.active) {
                    item {
                        TorrentStatusBanner(status = torrentStatus)
                    }
                }

                item {
                    Surface(
                        color = AmoledSurface,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, AmoledCardBorder, RoundedCornerShape(18.dp))
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    color = ElectricViolet.copy(alpha = 0.16f),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = request.category.label.uppercase(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SoftViolet,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                                Text(
                                    text = when {
                                        request.isLive -> "Live Stream • Media3 HLS"
                                        request.streamKind == StreamKind.TORRENT -> "BitTorrent HTTP Range • Media3"
                                        else -> "Media3 ExoPlayer"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TextSecondary
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = request.title,
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            if (request.subtitle.isNotBlank()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = request.subtitle,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary
                                )
                            }
                            if (nextEpCallback != null) {
                                Spacer(modifier = Modifier.height(14.dp))
                                Button(
                                    onClick = nextEpCallback,
                                    colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet, contentColor = Color.White),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .tvFocusRing(RoundedCornerShape(12.dp))
                                ) {
                                    Icon(Icons.Default.SkipNext, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Next Episode: ${request.nextEpisode?.title.orEmpty()}", fontWeight = FontWeight.SemiBold)
                                }
                            }
                            if (tryNextCallback != null) {
                                Spacer(modifier = Modifier.height(10.dp))
                                OutlinedButton(
                                    onClick = tryNextCallback,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .tvFocusRing(RoundedCornerShape(12.dp))
                                        .testTag("player_try_next_source_button")
                                ) {
                                    Icon(Icons.Default.SkipNext, contentDescription = null, tint = SoftViolet)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Switch Source (${request.fallbackStreams.size} left): ${fallbackStreamLabel.orEmpty()}",
                                        color = SoftViolet,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            if (cloudPartyEnabled && request.streamKind != StreamKind.TORRENT) {
                                Spacer(modifier = Modifier.height(10.dp))
                                OutlinedButton(
                                    onClick = { onHostWatchParty(request) },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .tvFocusRing(RoundedCornerShape(12.dp))
                                ) {
                                    Icon(Icons.Default.Groups, contentDescription = null, tint = SoftViolet)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Start Watch Party with This Stream", color = SoftViolet, fontWeight = FontWeight.SemiBold)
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
private fun TorrentStatusBanner(
    status: TorrentSessionStatus,
    modifier: Modifier = Modifier
) {
    Surface(
        color = AmoledElevated.copy(alpha = 0.94f),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, AmoledCardBorder, RoundedCornerShape(14.dp))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.CloudDownload, contentDescription = null, tint = SoftViolet, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = status.stateLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = SoftViolet,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = "${formatSpeed(status.downloadSpeedBytesPerSec)} • ${status.peersConnected}/${status.totalPeersFound} peers",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }
            if (status.totalBytes > 0L) {
                Spacer(modifier = Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { status.progressFraction },
                    color = ElectricViolet,
                    trackColor = AmoledCardBorder,
                    modifier = Modifier.fillMaxWidth().height(3.dp)
                )
            }
        }
    }
}

private fun formatSpeed(bytesPerSec: Long): String {
    return when {
        bytesPerSec >= 1_048_576L -> String.format("%.1f MB/s", bytesPerSec / 1_048_576f)
        bytesPerSec >= 1024L -> "${bytesPerSec / 1024L} KB/s"
        else -> "$bytesPerSec B/s"
    }
}
