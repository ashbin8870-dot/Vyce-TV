package com.cinedrop.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cinedrop.app.R
import com.cinedrop.app.data.model.MediaItemUi
import com.cinedrop.app.data.model.PartyMessage
import com.cinedrop.app.data.model.PartyStatus
import com.cinedrop.app.data.model.PlaybackState
import com.cinedrop.app.data.model.UiState
import com.cinedrop.app.data.model.WatchParty
import com.cinedrop.app.ui.player.VyseMediaPlayerSurface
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
fun WatchPartyScreen(
    currentUserId: String,
    openCinema: List<MediaItemUi>,
    myPartiesState: UiState<List<WatchParty>>,
    activePartyState: UiState<WatchParty?>,
    messagesState: UiState<List<PartyMessage>>,
    onCreateParty: (title: String, streamUrl: String, posterUrl: String) -> Unit,
    onJoinParty: (roomCode: String) -> Unit,
    onOpenParty: (partyId: String) -> Unit,
    onClosePartyView: () -> Unit,
    onSyncPlayback: (partyId: String, PlaybackState, Long) -> Unit,
    onEndOrLeaveParty: (WatchParty) -> Unit,
    onSendMessage: (WatchParty, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val activeParty = (activePartyState as? UiState.Success)?.data
    if (activeParty != null) {
        WatchPartyRoomView(
            party = activeParty,
            currentUserId = currentUserId,
            messagesState = messagesState,
            onBackToLobby = onClosePartyView,
            onSyncPlayback = onSyncPlayback,
            onEndOrLeaveParty = onEndOrLeaveParty,
            onSendMessage = onSendMessage,
            modifier = modifier
        )
        return
    }

    val isTv = rememberIsTvDevice()
    val horizontalInset = if (isTv) 32.dp else 16.dp
    var joinCode by remember { mutableStateOf("") }
    var showCreateSheet by remember { mutableStateOf(false) }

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
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(190.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .border(1.dp, ObsidianCardBorder, RoundedCornerShape(22.dp))
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_party_lounge),
                    contentDescription = "Watch Party Lounge",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, ObsidianBg.copy(alpha = 0.94f))
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(16.dp)
                ) {
                    Text(
                        text = "Watch Party",
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color.White
                    )
                    Text(
                        text = "Sync cinema playback and live chat with friends via room code.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
        }

        // Join by Room Code Card
        item {
            Surface(
                color = ObsidianSurface,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, ObsidianCardBorder, RoundedCornerShape(18.dp))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Join a Watch Party",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = joinCode,
                            onValueChange = { joinCode = it.uppercase().take(12) },
                            placeholder = { Text("Enter code (e.g. VY4K92)") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = ElectricCyan,
                                unfocusedBorderColor = ObsidianCardBorder
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("join_party_code_input")
                        )
                        Button(
                            onClick = {
                                if (joinCode.isNotBlank()) {
                                    onJoinParty(joinCode)
                                }
                            },
                            enabled = joinCode.length >= 4,
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = ObsidianBg),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .height(54.dp)
                                .tvFocusRing(RoundedCornerShape(12.dp))
                                .testTag("join_party_button")
                        ) {
                            Text("Join", fontWeight = FontWeight.Bold)
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = { showCreateSheet = true },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .tvFocusRing(RoundedCornerShape(12.dp))
                            .testTag("host_party_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, tint = ElectricCyan)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Host New Watch Party", color = ElectricCyan, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        item {
            Text(
                text = "Your Watch Parties",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        when (myPartiesState) {
            is UiState.Loading -> item {
                Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = ElectricCyan)
                }
            }
            is UiState.Error -> item {
                Text(myPartiesState.message, color = LiveCrimson, style = MaterialTheme.typography.bodySmall)
            }
            is UiState.Success -> {
                val openParties = myPartiesState.data.filter { it.partyStatus != PartyStatus.ENDED.name }
                if (openParties.isEmpty()) {
                    item {
                        Surface(
                            color = ObsidianSurface,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, ObsidianCardBorder, RoundedCornerShape(16.dp))
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(Icons.Default.Groups, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(36.dp))
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "No active watch parties yet",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Host a room or enter a friend's room code above to watch together.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        }
                    }
                } else {
                    items(openParties, key = { it.roomCode }) { party ->
                        Surface(
                            color = ObsidianSurface,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .tvFocusableCard(
                                    shape = RoundedCornerShape(16.dp),
                                    onClick = { onOpenParty(party.roomCode) }
                                )
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    color = ElectricCyan.copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text(
                                        text = party.roomCode,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = ElectricCyan,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = party.mediaTitle,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "Host: ${party.hostName} • ${party.memberUids.size} watching",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var customTitle by remember { mutableStateOf("") }
        var customUrl by remember { mutableStateOf("") }

        ModalBottomSheet(
            onDismissRequest = { showCreateSheet = false },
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
                    text = "Host a Watch Party",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Pick an Open Cinema film or paste any MP4/HLS stream URL:",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )

                openCinema.take(4).forEach { film ->
                    Surface(
                        color = ObsidianElevated,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .tvFocusableCard(
                                shape = RoundedCornerShape(12.dp),
                                onClick = {
                                    onCreateParty(film.title, film.streamUrl, film.posterUrl)
                                    showCreateSheet = false
                                }
                            )
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Movie, contentDescription = null, tint = ElectricCyan)
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(film.title, style = MaterialTheme.typography.titleSmall, color = Color.White)
                                Text(film.subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = customTitle,
                    onValueChange = { customTitle = it },
                    label = { Text("Custom Stream Title") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = customUrl,
                    onValueChange = { customUrl = it },
                    label = { Text("Stream URL (MP4 / M3U8)") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        onCreateParty(customTitle.ifBlank { "Custom Party Stream" }, customUrl, "")
                        showCreateSheet = false
                    },
                    enabled = customUrl.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = ObsidianBg),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .tvFocusRing(RoundedCornerShape(12.dp))
                ) {
                    Text("Launch Custom Party", fontWeight = FontWeight.Bold)
                }
                Spacer(modifier = Modifier.height(10.dp))
            }
        }
    }
}

@Composable
private fun WatchPartyRoomView(
    party: WatchParty,
    currentUserId: String,
    messagesState: UiState<List<PartyMessage>>,
    onBackToLobby: () -> Unit,
    onSyncPlayback: (partyId: String, PlaybackState, Long) -> Unit,
    onEndOrLeaveParty: (WatchParty) -> Unit,
    onSendMessage: (WatchParty, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val isTv = rememberIsTvDevice()
    val isHost = party.hostUid == currentUserId
    val clipboard = LocalClipboardManager.current
    var chatDraft by remember { mutableStateOf("") }
    val messages = (messagesState as? UiState.Success)?.data.orEmpty()

    BackHandler(onBack = onBackToLobby)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg)
    ) {
        // Room Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (isTv) 24.dp else 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBackToLobby,
                modifier = Modifier.tvFocusRing(CircleShape)
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to lobby", tint = Color.White)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = party.mediaTitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Code: ${party.roomCode}",
                        style = MaterialTheme.typography.labelMedium,
                        color = ElectricCyan
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    IconButton(
                        onClick = { clipboard.setText(AnnotatedString(party.roomCode)) },
                        modifier = Modifier
                            .size(48.dp)
                            .tvFocusRing(CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ContentCopy,
                            contentDescription = "Copy room code",
                            tint = ElectricCyan,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "• ${party.memberUids.size} watching",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
            OutlinedButton(
                onClick = { onEndOrLeaveParty(party) },
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                modifier = Modifier.tvFocusRing(RoundedCornerShape(10.dp))
            ) {
                Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null, tint = LiveCrimson, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(if (isHost) "End" else "Leave", color = LiveCrimson, style = MaterialTheme.typography.labelLarge)
            }
        }

        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            val useSplitLayout = isTv || maxWidth >= 840.dp

            if (useSplitLayout) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = if (isTv) 24.dp else 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1.7f)
                            .fillMaxSize()
                    ) {
                        VyseMediaPlayerSurface(
                            streamUrl = party.streamUrl,
                            title = party.mediaTitle,
                            isLive = false,
                            initialPositionMs = party.positionMs,
                            externalPlayWhenReady = if (isHost) null else (party.playbackState == PlaybackState.PLAYING.name),
                            externalSeekPositionMs = if (isHost) null else party.positionMs,
                            onPlaybackStateChanged = { playing, pos ->
                                if (isHost && party.partyStatus == PartyStatus.OPEN.name) {
                                    onSyncPlayback(
                                        party.roomCode,
                                        if (playing) PlaybackState.PLAYING else PlaybackState.PAUSED,
                                        pos
                                    )
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Surface(
                            color = ObsidianSurface,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = if (isHost) {
                                    "You are the Host — Play/Pause/Seek syncs to all room guests."
                                } else {
                                    "Synced with Host (${party.hostName}) • ${party.playbackState}"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = ElectricCyan,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                            )
                        }
                    }

                    Surface(
                        color = ObsidianSurface,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize()
                            .border(1.dp, ObsidianCardBorder, RoundedCornerShape(16.dp))
                    ) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            LazyColumn(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                                contentPadding = PaddingValues(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (messages.isEmpty()) {
                                    item {
                                        Text(
                                            text = "Room chat is live! Say hello to your watch party.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextSecondary
                                        )
                                    }
                                } else {
                                    items(messages, key = { it.id.ifBlank { "${it.senderUid}_${it.text.hashCode()}" } }) { msg ->
                                        val isMine = msg.senderUid == currentUserId
                                        Surface(
                                            color = if (isMine) ElectricCyan.copy(alpha = 0.14f) else ObsidianElevated,
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(modifier = Modifier.padding(10.dp)) {
                                                Text(
                                                    text = msg.senderName,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (isMine) ElectricCyan else MaterialTheme.colorScheme.secondary
                                                )
                                                Spacer(modifier = Modifier.height(2.dp))
                                                Text(
                                                    text = msg.text,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = Color.White
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(ObsidianElevated)
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = chatDraft,
                                    onValueChange = { chatDraft = it.take(500) },
                                    placeholder = { Text("Send a live reaction…") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(22.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = ElectricCyan,
                                        unfocusedBorderColor = ObsidianCardBorder
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("party_chat_input")
                                )
                                IconButton(
                                    onClick = {
                                        if (chatDraft.isNotBlank()) {
                                            onSendMessage(party, chatDraft)
                                            chatDraft = ""
                                        }
                                    },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .background(ElectricCyan, CircleShape)
                                        .tvFocusRing(CircleShape)
                                        .testTag("party_chat_send_button")
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send message", tint = ObsidianBg)
                                }
                            }
                        }
                    }
                }
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    // Synced Player
                    VyseMediaPlayerSurface(
                        streamUrl = party.streamUrl,
                        title = party.mediaTitle,
                        isLive = false,
                        initialPositionMs = party.positionMs,
                        externalPlayWhenReady = if (isHost) null else (party.playbackState == PlaybackState.PLAYING.name),
                        externalSeekPositionMs = if (isHost) null else party.positionMs,
                        onPlaybackStateChanged = { playing, pos ->
                            if (isHost && party.partyStatus == PartyStatus.OPEN.name) {
                                onSyncPlayback(
                                    party.roomCode,
                                    if (playing) PlaybackState.PLAYING else PlaybackState.PAUSED,
                                    pos
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                    )

                    // Sync Role Strip
                    Surface(
                        color = ObsidianSurface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (isHost) {
                                "You are the Host — Play/Pause/Seek syncs to all room guests."
                            } else {
                                "Synced with Host (${party.hostName}) • ${party.playbackState}"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricCyan,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                        )
                    }

                    // Live Chat Feed
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentPadding = PaddingValues(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (messages.isEmpty()) {
                            item {
                                Text(
                                    text = "Room chat is live! Say hello to your watch party.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        } else {
                            items(messages, key = { it.id.ifBlank { "${it.senderUid}_${it.text.hashCode()}" } }) { msg ->
                                val isMine = msg.senderUid == currentUserId
                                Surface(
                                    color = if (isMine) ElectricCyan.copy(alpha = 0.14f) else ObsidianElevated,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Text(
                                            text = msg.senderName,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isMine) ElectricCyan else MaterialTheme.colorScheme.secondary
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = msg.text,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = Color.White
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Chat Input Bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(ObsidianSurface)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = chatDraft,
                            onValueChange = { chatDraft = it.take(500) },
                            placeholder = { Text("Send a live reaction…") },
                            singleLine = true,
                            shape = RoundedCornerShape(22.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = ElectricCyan,
                                unfocusedBorderColor = ObsidianCardBorder
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("party_chat_input")
                        )
                        IconButton(
                            onClick = {
                                if (chatDraft.isNotBlank()) {
                                    onSendMessage(party, chatDraft)
                                    chatDraft = ""
                                }
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .background(ElectricCyan, CircleShape)
                                .tvFocusRing(CircleShape)
                                .testTag("party_chat_send_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send message", tint = ObsidianBg)
                        }
                    }
                }
            }
        }
    }
}
