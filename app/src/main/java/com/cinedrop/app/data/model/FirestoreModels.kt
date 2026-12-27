package com.cinedrop.app.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class SourceType(val label: String) {
    M3U_URL("M3U Playlist"),
    DIRECT_STREAM("Direct Stream"),
    MEDIA_SERVER("Media Server"),
    STREMIO_ADDON("Stremio Addon"),
    TORRENT_SOURCE("Torrent / Magnet"),
    HTML_STREAM("HTML Stream");

    companion object {
        fun fromRaw(raw: String?): SourceType =
            entries.firstOrNull { it.name == raw } ?: M3U_URL
    }
}

enum class PlaybackState {
    PLAYING,
    PAUSED;

    companion object {
        fun fromRaw(raw: String?): PlaybackState =
            entries.firstOrNull { it.name == raw } ?: PAUSED
    }
}

enum class PartyStatus {
    OPEN,
    ENDED;

    companion object {
        fun fromRaw(raw: String?): PartyStatus =
            entries.firstOrNull { it.name == raw } ?: OPEN
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val photoUrl: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class WatchlistItem(
    @DocumentId val id: String = "",
    val mediaId: String = "",
    val title: String = "",
    val category: String = MediaCategory.MOVIE.name,
    val posterUrl: String = "",
    val streamUrl: String = "",
    val subtitle: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = mapOf(
        "mediaId" to mediaId.take(128),
        "title" to title.take(200),
        "category" to MediaCategory.fromRaw(category).name,
        "posterUrl" to posterUrl.take(1000),
        "streamUrl" to streamUrl.take(1000),
        "subtitle" to subtitle.take(200),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class WatchProgress(
    @DocumentId val id: String = "",
    val mediaId: String = "",
    val title: String = "",
    val category: String = MediaCategory.MOVIE.name,
    val posterUrl: String = "",
    val streamUrl: String = "",
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MediaSourceConfig(
    @DocumentId val id: String = "",
    val name: String = "",
    val sourceType: String = SourceType.M3U_URL.name,
    val url: String = "",
    val channelCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class WatchParty(
    @DocumentId val id: String = "",
    val roomCode: String = "",
    val hostUid: String = "",
    val hostName: String = "",
    val mediaTitle: String = "",
    val streamUrl: String = "",
    val posterUrl: String = "",
    val playbackState: String = PlaybackState.PLAYING.name,
    val positionMs: Long = 0L,
    val partyStatus: String = PartyStatus.OPEN.name,
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PartyMessage(
    @DocumentId val id: String = "",
    val senderUid: String = "",
    val senderName: String = "",
    val text: String = "",
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null
)
