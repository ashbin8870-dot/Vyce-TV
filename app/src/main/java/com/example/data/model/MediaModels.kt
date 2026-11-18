package com.example.data.model

enum class MediaCategory(val label: String) {
    MOVIE("Cinema"),
    ANIME("Anime"),
    LIVE_TV("Live TV"),
    AUDIOBOOK("Audiobook"),
    CUSTOM("Custom");

    companion object {
        fun fromRaw(raw: String?): MediaCategory =
            entries.firstOrNull { it.name == raw } ?: MOVIE
    }
}

data class AudioChapter(
    val title: String,
    val streamUrl: String,
    val durationLabel: String = ""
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
    val year: String = "",
    val rating: String = "",
    val durationLabel: String = "",
    val genres: List<String> = emptyList(),
    val isLive: Boolean = false,
    val sourceLabel: String = "",
    val chapters: List<AudioChapter> = emptyList()
)

data class M3uChannel(
    val id: String,
    val name: String,
    val streamUrl: String,
    val logoUrl: String = "",
    val group: String = "General",
    val sourceName: String = "M3U Playlist"
)
