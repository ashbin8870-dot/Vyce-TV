package com.example.data.model

enum class MediaCategory(val label: String) {
    MOVIE("Cinema"),
    SERIES("Series"),
    LIVE_TV("Live TV"),
    TORRENT("Torrent"),
    HTML_STREAM("HTML Stream"),
    CUSTOM("Custom");

    companion object {
        fun fromRaw(raw: String?): MediaCategory =
            entries.firstOrNull { it.name == raw } ?: MOVIE
    }
}

enum class StreamKind(val badge: String) {
    DIRECT_VIDEO("DIRECT"),
    TORRENT("TORRENT"),
    HTML_PAGE("HTML5");

    companion object {
        fun fromRaw(raw: String?): StreamKind =
            entries.firstOrNull { it.name == raw } ?: DIRECT_VIDEO
    }
}

data class StreamOption(
    val id: String,
    val title: String,
    val description: String = "",
    val kind: StreamKind = StreamKind.DIRECT_VIDEO,
    val url: String = "",
    val infoHash: String = "",
    val fileIdx: Int? = null,
    val trackers: List<String> = emptyList(),
    val addonName: String = ""
)

data class MediaItemUi(
    val id: String,
    val title: String,
    val subtitle: String,
    val description: String,
    val category: MediaCategory,
    val posterUrl: String,
    val bannerUrl: String = posterUrl,
    val streamUrl: String = "",
    val streamKind: StreamKind = StreamKind.DIRECT_VIDEO,
    val year: String = "",
    val rating: String = "",
    val durationLabel: String = "",
    val genres: List<String> = emptyList(),
    val isLive: Boolean = false,
    val sourceLabel: String = "",
    val imdbId: String = "",
    val stremioType: String = "movie",
    val infoHash: String = "",
    val fileIdx: Int? = null,
    val trackers: List<String> = emptyList(),
    val streams: List<StreamOption> = emptyList()
)

data class M3uChannel(
    val id: String,
    val name: String,
    val streamUrl: String,
    val logoUrl: String = "",
    val group: String = "General",
    val sourceName: String = "M3U Playlist"
)
