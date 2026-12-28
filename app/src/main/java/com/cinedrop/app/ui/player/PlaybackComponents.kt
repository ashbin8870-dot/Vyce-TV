package com.cinedrop.app.ui.player

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.net.Uri
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import com.cinedrop.app.data.model.StremioSubtitleTrack
import com.cinedrop.app.ui.theme.AmoledCardBorder
import com.cinedrop.app.ui.theme.AmoledElevated
import com.cinedrop.app.ui.theme.AmoledSurface
import com.cinedrop.app.ui.theme.ElectricViolet
import com.cinedrop.app.ui.theme.LiveCrimson
import com.cinedrop.app.ui.theme.SoftViolet
import com.cinedrop.app.ui.theme.TextSecondary
import com.cinedrop.app.ui.tv.rememberIsTvDevice
import com.cinedrop.app.ui.tv.tvFocusRing
import com.cinedrop.app.ui.tv.tvFocusableCard
import kotlinx.coroutines.delay

private data class MediaTrackChoice(
    val id: String,
    val label: String,
    val groupIndex: Int = -1,
    val trackIndex: Int = -1,
    val addonSubUrl: String? = null,
    val selected: Boolean
)

@OptIn(UnstableApi::class)
@Composable
fun VyseMediaPlayerSurface(
    streamUrl: String,
    title: String,
    isLive: Boolean,
    initialPositionMs: Long = 0L,
    httpHeaders: Map<String, String> = emptyMap(),
    subtitles: List<StremioSubtitleTrack> = emptyList(),
    preferredSubtitleLang: String = "",
    externalPlayWhenReady: Boolean? = null,
    externalSeekPositionMs: Long? = null,
    isFullscreen: Boolean = false,
    fallbackStreamLabel: String? = null,
    onToggleFullscreen: (() -> Unit)? = null,
    onOpenExternal: (() -> Unit)? = null,
    onTryNextStream: (() -> Unit)? = null,
    onNextEpisode: (() -> Unit)? = null,
    onPlaybackStateChanged: ((isPlaying: Boolean, positionMs: Long) -> Unit)? = null,
    onProgressTick: ((positionMs: Long, durationMs: Long) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val isTv = rememberIsTvDevice()
    val sharedOkHttp = remember {
        OkHttpClient.Builder()
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .build()
    }
    val exoPlayer = remember(context, httpHeaders) {
        val userAgent = httpHeaders.entries.firstOrNull {
            it.key.equals("User-Agent", ignoreCase = true)
        }?.value ?: "CineDrop/1.0.0 (Android; Media3)"
        val extraHeaders = httpHeaders.filterKeys { !it.equals("User-Agent", ignoreCase = true) }
        val httpFactory = OkHttpDataSource.Factory(sharedOkHttp)
            .setUserAgent(userAgent)
            .apply {
                if (extraHeaders.isNotEmpty()) {
                    setDefaultRequestProperties(extraHeaders)
                }
            }
        val dataSourceFactory = DefaultDataSource.Factory(context, httpFactory)
        val renderersFactory = DefaultRenderersFactory(context)
            .setEnableDecoderFallback(true)
        ExoPlayer.Builder(context, renderersFactory)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .build()
    }

    var isPlaying by remember { mutableStateOf(true) }
    var isBuffering by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var subtitleNotice by remember { mutableStateOf<String?>(null) }
    var positionMs by remember { mutableLongStateOf(initialPositionMs) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var showControls by remember { mutableStateOf(true) }
    var isMuted by remember { mutableStateOf(false) }
    var speedIndex by remember { mutableIntStateOf(1) }
    val speeds = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
    var resizeMode by remember { mutableIntStateOf(AspectRatioFrameLayout.RESIZE_MODE_FIT) }

    var currentTracks by remember(exoPlayer) { mutableStateOf(Tracks.EMPTY) }
    var showAudioPicker by remember { mutableStateOf(false) }
    var showSubtitlePicker by remember { mutableStateOf(false) }

    var failedAddonSubUrls by remember(streamUrl) { mutableStateOf<Set<String>>(emptySet()) }
    var selectedAddonSubUrl by remember(streamUrl, subtitles, preferredSubtitleLang) {
        val defaultMatch = if (preferredSubtitleLang.isBlank()) {
            null
        } else {
            subtitles.firstOrNull { sub ->
                sub.lang.equals(preferredSubtitleLang, ignoreCase = true) ||
                    sub.lang.startsWith(preferredSubtitleLang.take(2), ignoreCase = true)
            }?.url
        }
        mutableStateOf(defaultMatch)
    }
    var resumeOnReloadMs by remember(streamUrl) { mutableLongStateOf(initialPositionMs) }

    val audioChoices = remember(currentTracks) { extractTrackChoices(currentTracks, C.TRACK_TYPE_AUDIO) }
    val embeddedTextChoices = remember(currentTracks) { extractTrackChoices(currentTracks, C.TRACK_TYPE_TEXT) }
    val addonSubChoices = remember(subtitles, selectedAddonSubUrl, failedAddonSubUrls) {
        subtitles.filterNot { it.url in failedAddonSubUrls }.mapIndexed { idx, sub ->
            MediaTrackChoice(
                id = "addon_sub_${idx}_${sub.id}",
                label = "${sub.lang.uppercase()} • Addon (${sub.id.take(16)})",
                addonSubUrl = sub.url,
                selected = selectedAddonSubUrl == sub.url
            )
        }
    }
    val combinedTextChoices = remember(embeddedTextChoices, addonSubChoices) {
        (embeddedTextChoices + addonSubChoices)
    }
    val subtitlesDisabled = remember(embeddedTextChoices, selectedAddonSubUrl) {
        embeddedTextChoices.none { it.selected } && selectedAddonSubUrl == null
    }

    val playPauseFocusRequester = remember { FocusRequester() }
    val retryFocusRequester = remember { FocusRequester() }

    LaunchedEffect(exoPlayer, preferredSubtitleLang, selectedAddonSubUrl) {
        val builder = exoPlayer.trackSelectionParameters.buildUpon()
        if (preferredSubtitleLang.isBlank() && selectedAddonSubUrl == null) {
            builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
        } else {
            builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            if (preferredSubtitleLang.isNotBlank()) {
                builder.setPreferredTextLanguage(preferredSubtitleLang)
            }
        }
        exoPlayer.trackSelectionParameters = builder.build()
    }

    LaunchedEffect(exoPlayer, streamUrl, initialPositionMs, selectedAddonSubUrl) {
        errorMessage = null
        isBuffering = true
        val activeAddonTrack = subtitles.firstOrNull {
            it.url == selectedAddonSubUrl && it.url !in failedAddonSubUrls
        }
        val subtitleConfigs = if (activeAddonTrack != null) {
            listOf(
                MediaItem.SubtitleConfiguration.Builder(Uri.parse(activeAddonTrack.url))
                    .setMimeType(guessSubtitleMimeType(activeAddonTrack.url))
                    .setLanguage(activeAddonTrack.lang.ifBlank { "und" })
                    .setLabel("${activeAddonTrack.lang.uppercase()} • ${activeAddonTrack.id.take(18)}")
                    .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                    .build()
            )
        } else {
            emptyList()
        }
        val mediaItem = MediaItem.Builder()
            .setUri(streamUrl)
            .setSubtitleConfigurations(subtitleConfigs)
            .build()
        exoPlayer.setMediaItem(mediaItem)
        val seekTarget = if (resumeOnReloadMs > 0L) resumeOnReloadMs else initialPositionMs
        if (seekTarget > 0L && !isLive) {
            exoPlayer.seekTo(seekTarget)
        }
        exoPlayer.prepare()
        exoPlayer.playWhenReady = externalPlayWhenReady ?: true
    }

    LaunchedEffect(externalPlayWhenReady) {
        if (externalPlayWhenReady != null) {
            exoPlayer.playWhenReady = externalPlayWhenReady
        }
    }

    LaunchedEffect(externalSeekPositionMs) {
        if (externalSeekPositionMs != null && !isLive) {
            val delta = kotlin.math.abs(exoPlayer.currentPosition - externalSeekPositionMs)
            if (delta > 3500L) {
                exoPlayer.seekTo(externalSeekPositionMs)
            }
        }
    }

    // Pause video cleanly when app moves into background (TV-NP compliance)
    DisposableEffect(lifecycleOwner, exoPlayer) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) {
                exoPlayer.pause()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                onPlaybackStateChanged?.invoke(playing, exoPlayer.currentPosition)
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_READY) {
                    durationMs = exoPlayer.duration.coerceAtLeast(0L)
                    errorMessage = null
                }
            }

            override fun onTracksChanged(tracks: Tracks) {
                currentTracks = tracks
            }

            override fun onPlayerError(error: PlaybackException) {
                val activeSub = selectedAddonSubUrl
                if (activeSub != null) {
                    // Fault tolerance: strip failing sidecar subtitle URL and retry video playback seamlessly
                    resumeOnReloadMs = exoPlayer.currentPosition.coerceAtLeast(initialPositionMs)
                    failedAddonSubUrls = failedAddonSubUrls + activeSub
                    selectedAddonSubUrl = null
                    subtitleNotice = "External subtitle failed to load — playing video without it"
                    return
                }
                isBuffering = false
                errorMessage = error.localizedMessage ?: "Unable to play this stream"
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            onProgressTick?.invoke(exoPlayer.currentPosition.coerceAtLeast(0L), exoPlayer.duration.coerceAtLeast(0L))
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    LaunchedEffect(exoPlayer, streamUrl) {
        var tick = 0
        while (true) {
            delay(500L)
            positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            val dur = exoPlayer.duration
            if (dur > 0L) durationMs = dur
            tick++
            if (tick % 16 == 0 && exoPlayer.isPlaying) {
                onProgressTick?.invoke(positionMs, durationMs)
            }
        }
    }

    LaunchedEffect(showControls, isPlaying, showAudioPicker, showSubtitlePicker) {
        if (showControls && isPlaying && !showAudioPicker && !showSubtitlePicker) {
            delay(4500L)
            showControls = false
        }
    }

    LaunchedEffect(isTv, showControls, errorMessage, showAudioPicker, showSubtitlePicker) {
        if (isTv && !showAudioPicker && !showSubtitlePicker) {
            if (errorMessage != null) {
                runCatching { retryFocusRequester.requestFocus() }
            } else if (showControls) {
                runCatching { playPauseFocusRequester.requestFocus() }
            }
        }
    }

    Box(
        modifier = modifier
            .background(Color.Black)
            .focusable()
            .onPreviewKeyEvent { keyEvent ->
                if (keyEvent.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                if (showAudioPicker || showSubtitlePicker) return@onPreviewKeyEvent false
                when (keyEvent.key) {
                    Key.MediaPlayPause -> {
                        if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                        showControls = true
                        true
                    }
                    Key.MediaPlay -> {
                        exoPlayer.play()
                        showControls = true
                        true
                    }
                    Key.MediaPause -> {
                        exoPlayer.pause()
                        showControls = true
                        true
                    }
                    Key.MediaRewind -> {
                        if (!isLive) {
                            val target = (exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L)
                            exoPlayer.seekTo(target)
                            onPlaybackStateChanged?.invoke(isPlaying, target)
                        }
                        showControls = true
                        true
                    }
                    Key.MediaFastForward -> {
                        if (!isLive) {
                            val max = if (durationMs > 0L) durationMs else Long.MAX_VALUE
                            val target = (exoPlayer.currentPosition + 10_000L).coerceAtMost(max)
                            exoPlayer.seekTo(target)
                            onPlaybackStateChanged?.invoke(isPlaying, target)
                        }
                        showControls = true
                        true
                    }
                    Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                        if (!showControls) {
                            showControls = true
                            true
                        } else {
                            false
                        }
                    }
                    Key.DirectionLeft -> {
                        if (!showControls && !isLive) {
                            val target = (exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L)
                            exoPlayer.seekTo(target)
                            onPlaybackStateChanged?.invoke(isPlaying, target)
                            showControls = true
                            true
                        } else {
                            false
                        }
                    }
                    Key.DirectionRight -> {
                        if (!showControls && !isLive) {
                            val max = if (durationMs > 0L) durationMs else Long.MAX_VALUE
                            val target = (exoPlayer.currentPosition + 10_000L).coerceAtMost(max)
                            exoPlayer.seekTo(target)
                            onPlaybackStateChanged?.invoke(isPlaying, target)
                            showControls = true
                            true
                        } else {
                            false
                        }
                    }
                    Key.DirectionUp, Key.DirectionDown -> {
                        if (!showControls) {
                            showControls = true
                            true
                        } else {
                            false
                        }
                    }
                    else -> false
                }
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { showControls = !showControls }
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = exoPlayer
                    useController = false
                    keepScreenOn = true
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                }
            },
            update = { view ->
                if (view.player !== exoPlayer) {
                    view.player = exoPlayer
                }
                view.resizeMode = resizeMode
            },
            modifier = Modifier.fillMaxSize()
        )

        if (isBuffering && errorMessage == null) {
            CircularProgressIndicator(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(44.dp),
                color = ElectricViolet,
                strokeWidth = 3.dp
            )
        }

        if (subtitleNotice != null && errorMessage == null) {
            LaunchedEffect(subtitleNotice) {
                delay(3500L)
                subtitleNotice = null
            }
            Surface(
                color = AmoledElevated.copy(alpha = 0.92f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 80.dp, start = 16.dp, end = 16.dp)
            ) {
                Text(
                    text = subtitleNotice.orEmpty(),
                    style = MaterialTheme.typography.labelSmall,
                    color = SoftViolet,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }

        if (errorMessage != null) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Playback Interrupted",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = errorMessage.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.75f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = {
                            errorMessage = null
                            isBuffering = true
                            exoPlayer.prepare()
                            exoPlayer.play()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet, contentColor = Color.White),
                        modifier = Modifier
                            .focusRequester(retryFocusRequester)
                            .tvFocusRing(RoundedCornerShape(24.dp))
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Retry")
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Retry", fontWeight = FontWeight.SemiBold)
                    }
                    if (onTryNextStream != null) {
                        Button(
                            onClick = onTryNextStream,
                            colors = ButtonDefaults.buttonColors(containerColor = AmoledElevated, contentColor = SoftViolet),
                            modifier = Modifier.tvFocusRing(RoundedCornerShape(24.dp))
                        ) {
                            Icon(Icons.Default.SkipNext, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(fallbackStreamLabel ?: "Next Source")
                        }
                    }
                    if (onOpenExternal != null) {
                        Button(
                            onClick = onOpenExternal,
                            colors = ButtonDefaults.buttonColors(containerColor = AmoledElevated, contentColor = Color.White),
                            modifier = Modifier.tvFocusRing(RoundedCornerShape(24.dp))
                        ) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("External")
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = showControls && errorMessage == null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.70f),
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.85f)
                            )
                        )
                    )
                    .padding(if (isTv) 28.dp else 12.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        if (isLive) {
                            Surface(
                                color = LiveCrimson,
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = "LIVE",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        Text(
                            text = title,
                            style = if (isTv) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleSmall,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (audioChoices.isNotEmpty()) {
                            IconButton(
                                onClick = { showAudioPicker = true },
                                modifier = Modifier
                                    .tvFocusRing(CircleShape)
                                    .testTag("player_audio_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.GraphicEq,
                                    contentDescription = "Audio tracks",
                                    tint = if (audioChoices.size > 1) SoftViolet else Color.White
                                )
                            }
                        }
                        if (combinedTextChoices.isNotEmpty()) {
                            IconButton(
                                onClick = { showSubtitlePicker = true },
                                modifier = Modifier
                                    .tvFocusRing(CircleShape)
                                    .testTag("player_subtitles_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ClosedCaption,
                                    contentDescription = "Subtitles",
                                    tint = if (!subtitlesDisabled) ElectricViolet else Color.White
                                )
                            }
                        }
                        IconButton(
                            onClick = {
                                isMuted = !isMuted
                                exoPlayer.volume = if (isMuted) 0f else 1f
                            },
                            modifier = Modifier
                                .tvFocusRing(CircleShape)
                                .testTag("player_mute_button")
                        ) {
                            Icon(
                                imageVector = if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = if (isMuted) "Unmute" else "Mute",
                                tint = Color.White
                            )
                        }
                        if (!isLive) {
                            IconButton(
                                onClick = {
                                    speedIndex = (speedIndex + 1) % speeds.size
                                    exoPlayer.playbackParameters = PlaybackParameters(speeds[speedIndex])
                                },
                                modifier = Modifier
                                    .tvFocusRing(RoundedCornerShape(8.dp))
                                    .testTag("player_speed_button")
                            ) {
                                Surface(
                                    color = Color.White.copy(alpha = 0.16f),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = "${speeds[speedIndex]}x",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SoftViolet,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                        IconButton(
                            onClick = {
                                resizeMode = when (resizeMode) {
                                    AspectRatioFrameLayout.RESIZE_MODE_FIT -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                    AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                                    else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                                }
                            },
                            modifier = Modifier
                                .tvFocusRing(CircleShape)
                                .testTag("player_aspect_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.AspectRatio,
                                contentDescription = "Toggle aspect ratio",
                                tint = Color.White
                            )
                        }
                        if (onNextEpisode != null) {
                            IconButton(
                                onClick = onNextEpisode,
                                modifier = Modifier
                                    .tvFocusRing(CircleShape)
                                    .testTag("player_next_episode_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.SkipNext,
                                    contentDescription = "Next episode",
                                    tint = SoftViolet
                                )
                            }
                        }
                        if (onOpenExternal != null) {
                            IconButton(
                                onClick = onOpenExternal,
                                modifier = Modifier
                                    .tvFocusRing(CircleShape)
                                    .testTag("player_external_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                    contentDescription = "Open in external player",
                                    tint = Color.White
                                )
                            }
                        }
                        if (!isTv && onToggleFullscreen != null) {
                            IconButton(
                                onClick = onToggleFullscreen,
                                modifier = Modifier
                                    .tvFocusRing(CircleShape)
                                    .testTag("player_fullscreen_button")
                            ) {
                                Icon(
                                    imageVector = if (isFullscreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                                    contentDescription = if (isFullscreen) "Exit fullscreen" else "Fullscreen",
                                    tint = Color.White
                                )
                            }
                        }
                    }
                }

                // Center Transport Controls
                Row(
                    modifier = Modifier.align(Alignment.Center),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(24.dp)
                ) {
                    if (!isLive) {
                        IconButton(
                            onClick = {
                                val target = (exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L)
                                exoPlayer.seekTo(target)
                                onPlaybackStateChanged?.invoke(isPlaying, target)
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .tvFocusRing(CircleShape)
                                .background(Color.Black.copy(alpha = 0.5f), CircleShape)
                                .testTag("player_replay_10")
                        ) {
                            Icon(Icons.Default.Replay10, contentDescription = "Rewind 10 seconds", tint = Color.White)
                        }
                    }

                    IconButton(
                        onClick = {
                            if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                        },
                        modifier = Modifier
                            .size(62.dp)
                            .focusRequester(playPauseFocusRequester)
                            .tvFocusRing(CircleShape, focusedBorderColor = Color.White)
                            .background(ElectricViolet, CircleShape)
                            .testTag("player_play_pause")
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = Color.White,
                            modifier = Modifier.size(34.dp)
                        )
                    }

                    if (!isLive) {
                        IconButton(
                            onClick = {
                                val max = if (durationMs > 0L) durationMs else Long.MAX_VALUE
                                val target = (exoPlayer.currentPosition + 10_000L).coerceAtMost(max)
                                exoPlayer.seekTo(target)
                                onPlaybackStateChanged?.invoke(isPlaying, target)
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .tvFocusRing(CircleShape)
                                .background(Color.Black.copy(alpha = 0.5f), CircleShape)
                                .testTag("player_forward_10")
                        ) {
                            Icon(Icons.Default.Forward10, contentDescription = "Forward 10 seconds", tint = Color.White)
                        }
                    }
                }

                // Bottom seekbar
                if (!isLive && durationMs > 0L) {
                    var isDragging by remember { mutableStateOf(false) }
                    var sliderFraction by remember { mutableFloatStateOf(0f) }
                    val fraction = if (isDragging) sliderFraction else (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomCenter)
                    ) {
                        Slider(
                            value = fraction,
                            onValueChange = {
                                isDragging = true
                                sliderFraction = it
                            },
                            onValueChangeFinished = {
                                val target = (sliderFraction * durationMs).toLong()
                                exoPlayer.seekTo(target)
                                isDragging = false
                                onPlaybackStateChanged?.invoke(isPlaying, target)
                            },
                            colors = SliderDefaults.colors(
                                thumbColor = ElectricViolet,
                                activeTrackColor = ElectricViolet,
                                inactiveTrackColor = Color.White.copy(alpha = 0.28f)
                            ),
                            modifier = Modifier.testTag("player_seekbar")
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = formatMediaDuration(if (isDragging) (sliderFraction * durationMs).toLong() else positionMs),
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White
                            )
                            Text(
                                text = formatMediaDuration(durationMs),
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White.copy(alpha = 0.7f)
                            )
                        }
                    }
                }
            }
        }

        if (showAudioPicker) {
            TrackSelectionOverlay(
                title = "Audio Tracks",
                includeOffOption = false,
                offSelected = false,
                choices = audioChoices,
                onSelectOff = {},
                onSelectChoice = { choice ->
                    val group = currentTracks.groups.getOrNull(choice.groupIndex)
                    if (group != null) {
                        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters.buildUpon()
                            .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
                            .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
                            .addOverride(TrackSelectionOverride(group.mediaTrackGroup, choice.trackIndex))
                            .build()
                    }
                    showAudioPicker = false
                },
                onDismiss = { showAudioPicker = false }
            )
        }

        if (showSubtitlePicker) {
            TrackSelectionOverlay(
                title = "Subtitles",
                includeOffOption = true,
                offSelected = subtitlesDisabled,
                choices = combinedTextChoices,
                onSelectOff = {
                    if (selectedAddonSubUrl != null) {
                        resumeOnReloadMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                        selectedAddonSubUrl = null
                    }
                    exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters.buildUpon()
                        .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                        .build()
                    showSubtitlePicker = false
                },
                onSelectChoice = { choice ->
                    if (choice.addonSubUrl != null) {
                        resumeOnReloadMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                        selectedAddonSubUrl = choice.addonSubUrl
                        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters.buildUpon()
                            .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                            .build()
                    } else {
                        if (selectedAddonSubUrl != null) {
                            resumeOnReloadMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                            selectedAddonSubUrl = null
                        }
                        val group = currentTracks.groups.getOrNull(choice.groupIndex)
                        if (group != null) {
                            exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters.buildUpon()
                                .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                                .addOverride(TrackSelectionOverride(group.mediaTrackGroup, choice.trackIndex))
                                .build()
                        }
                    }
                    showSubtitlePicker = false
                },
                onDismiss = { showSubtitlePicker = false }
            )
        }
    }
}

@Composable
private fun TrackSelectionOverlay(
    title: String,
    includeOffOption: Boolean,
    offSelected: Boolean,
    choices: List<MediaTrackChoice>,
    onSelectOff: () -> Unit,
    onSelectChoice: (MediaTrackChoice) -> Unit,
    onDismiss: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.72f))
            .clickable { onDismiss() },
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = AmoledSurface,
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier
                .widthIn(max = 420.dp)
                .fillMaxWidth(0.88f)
                .border(1.dp, AmoledCardBorder, RoundedCornerShape(20.dp))
                .clickable(enabled = false) {}
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(title, style = MaterialTheme.typography.titleLarge, color = Color.White)
                    IconButton(onClick = onDismiss, modifier = Modifier.tvFocusRing(CircleShape)) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = TextSecondary)
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                LazyColumn(
                    modifier = Modifier.heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (includeOffOption) {
                        item {
                            TrackChoiceRow(
                                label = "Off (No Subtitles)",
                                selected = offSelected,
                                onClick = onSelectOff
                            )
                        }
                    }
                    if (choices.isEmpty()) {
                        item {
                            Text(
                                text = "No tracks detected for this stream yet.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                        }
                    } else {
                        items(choices, key = { it.id }) { choice ->
                            TrackChoiceRow(
                                label = choice.label,
                                selected = choice.selected,
                                onClick = { onSelectChoice(choice) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TrackChoiceRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        color = if (selected) ElectricViolet.copy(alpha = 0.18f) else AmoledElevated,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .tvFocusableCard(
                shape = RoundedCornerShape(12.dp),
                unfocusedBorderColor = if (selected) ElectricViolet else AmoledCardBorder,
                onClick = onClick
            )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (selected) {
                Icon(Icons.Default.Check, contentDescription = "Selected", tint = ElectricViolet, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@OptIn(UnstableApi::class)
private fun extractTrackChoices(tracks: Tracks, trackType: Int): List<MediaTrackChoice> {
    val result = mutableListOf<MediaTrackChoice>()
    tracks.groups.forEachIndexed { groupIdx, group ->
        if (group.type == trackType && group.isSupported) {
            for (trackIdx in 0 until group.length) {
                if (!group.isTrackSupported(trackIdx)) continue
                val format = group.getTrackFormat(trackIdx)
                val lang = format.language?.takeIf { it.isNotBlank() && it != "und" }?.uppercase()
                val labelPart = format.label?.takeIf { it.isNotBlank() }
                val channelsPart = when (format.channelCount) {
                    1 -> "Mono"
                    2 -> "Stereo"
                    6 -> "5.1"
                    8 -> "7.1"
                    else -> if (format.channelCount > 0) "${format.channelCount}ch" else null
                }
                val codecPart = format.codecs?.substringBefore(".")?.uppercase()
                val display = listOfNotNull(labelPart, lang, channelsPart, codecPart)
                    .distinct()
                    .joinToString(" • ")
                    .ifBlank {
                        if (trackType == C.TRACK_TYPE_AUDIO) "Audio Track ${result.size + 1}" else "Subtitle ${result.size + 1}"
                    }
                result.add(
                    MediaTrackChoice(
                        id = "${trackType}_${groupIdx}_$trackIdx",
                        label = display,
                        groupIndex = groupIdx,
                        trackIndex = trackIdx,
                        selected = group.isTrackSelected(trackIdx)
                    )
                )
            }
        }
    }
    return result
}

private fun guessSubtitleMimeType(url: String): String {
    val clean = url.substringBefore("?").lowercase()
    return when {
        clean.endsWith(".vtt") -> MimeTypes.TEXT_VTT
        clean.endsWith(".ass") || clean.endsWith(".ssa") -> MimeTypes.TEXT_SSA
        clean.endsWith(".ttml") || clean.endsWith(".xml") -> MimeTypes.APPLICATION_TTML
        else -> MimeTypes.APPLICATION_SUBRIP
    }
}

fun formatMediaDuration(ms: Long): String {
    val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0) {
        String.format("%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format("%02d:%02d", minutes, seconds)
    }
}

tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

fun Activity.setLandscapeFullscreen(enabled: Boolean) {
    requestedOrientation = if (enabled) {
        ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
    } else {
        ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    }
}
