package com.example.ui.player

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
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Groups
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.StreamKind
import com.example.data.remote.TorrentSessionStatus
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianCardBorder
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.TextSecondary
import com.example.ui.tv.rememberIsTvDevice
import com.example.ui.tv.tvFocusRing
import com.example.ui.viewmodel.PlaybackRequest

@Composable
fun PlayerScreen(
    request: PlaybackRequest,
    torrentStatus: TorrentSessionStatus,
    onClose: () -> Unit,
    onSwitchHtmlToNative: (title: String, streamUrl: String) -> Unit,
    onHostWatchParty: (PlaybackRequest) -> Unit,
    onSaveProgress: (Long, Long) -> Unit
) {
    if (request.streamKind == StreamKind.HTML_PAGE) {
        HtmlStreamPlayerScreen(
            title = request.title,
            htmlOrUrl = request.streamUrl,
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

    if (isTv) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ObsidianBg)
        ) {
            VyseMediaPlayerSurface(
                streamUrl = request.streamUrl,
                title = request.title,
                isLive = request.isLive,
                initialPositionMs = request.initialPositionMs,
                isFullscreen = true,
                onToggleFullscreen = null,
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
            .background(ObsidianBg)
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
                if (request.streamKind != StreamKind.TORRENT) {
                    OutlinedButton(
                        onClick = { onHostWatchParty(request) },
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier
                            .tvFocusRing(RoundedCornerShape(12.dp))
                            .testTag("player_host_party_button")
                    ) {
                        Icon(Icons.Default.Groups, contentDescription = null, modifier = Modifier.size(16.dp), tint = ElectricCyan)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Party", style = MaterialTheme.typography.labelLarge, color = ElectricCyan)
                    }
                }
            }
        }

        VyseMediaPlayerSurface(
            streamUrl = request.streamUrl,
            title = request.title,
            isLive = request.isLive,
            initialPositionMs = request.initialPositionMs,
            isFullscreen = isFullscreen,
            onToggleFullscreen = {
                isFullscreen = !isFullscreen
                context.findActivity()?.setLandscapeFullscreen(isFullscreen)
            },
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
                        color = ObsidianSurface,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, ObsidianCardBorder, RoundedCornerShape(18.dp))
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    color = ElectricCyan.copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = request.category.label.uppercase(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ElectricCyan,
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
                            if (request.streamKind != StreamKind.TORRENT) {
                                Spacer(modifier = Modifier.height(14.dp))
                                Button(
                                    onClick = { onHostWatchParty(request) },
                                    colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .tvFocusRing(RoundedCornerShape(12.dp))
                                ) {
                                    Icon(Icons.Default.Groups, contentDescription = null, tint = ObsidianBg)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Start Watch Party with This Stream", color = ObsidianBg, fontWeight = FontWeight.SemiBold)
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
        color = ObsidianElevated.copy(alpha = 0.92f),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, ObsidianCardBorder, RoundedCornerShape(14.dp))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.CloudDownload, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = status.stateLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = ElectricCyan,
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
                    color = ElectricCyan,
                    trackColor = ObsidianCardBorder,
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
