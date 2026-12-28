package com.cinedrop.app.data.remote

import android.content.Context
import com.cinedrop.app.data.model.MediaCategory
import com.cinedrop.app.data.model.MediaItemUi
import com.cinedrop.app.data.model.MediaSourceConfig
import com.cinedrop.app.data.model.SourceType
import com.cinedrop.app.data.model.StreamKind
import com.cinedrop.app.data.model.WatchProgress
import com.cinedrop.app.data.model.WatchlistItem
import com.google.firebase.Timestamp
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class LocalMediaRecord(
    val mediaId: String,
    val title: String,
    val category: String = MediaCategory.MOVIE.name,
    val posterUrl: String = "",
    val bannerUrl: String = "",
    val streamUrl: String = "",
    val subtitle: String = "",
    val imdbId: String = "",
    val stremioType: String = "movie",
    val stremioAddonUrl: String = "",
    val streamKind: String = StreamKind.DIRECT_VIDEO.name,
    val updatedAtMs: Long = 0L
) {
    fun toWatchlistItem(): WatchlistItem = WatchlistItem(
        id = mediaId,
        mediaId = mediaId,
        title = title,
        category = category,
        posterUrl = posterUrl,
        streamUrl = streamUrl,
        subtitle = subtitle,
        createdAt = Timestamp(updatedAtMs / 1000L, 0),
        updatedAt = Timestamp(updatedAtMs / 1000L, 0)
    )

    fun toMediaItemUi(): MediaItemUi = MediaItemUi(
        id = mediaId,
        title = title,
        subtitle = subtitle,
        description = subtitle.ifBlank { "Saved in CineDrop Library." },
        category = MediaCategory.fromRaw(category),
        posterUrl = posterUrl,
        bannerUrl = bannerUrl.ifBlank { posterUrl },
        streamUrl = streamUrl,
        streamKind = StreamKind.fromRaw(streamKind),
        imdbId = imdbId,
        stremioType = stremioType,
        stremioAddonUrl = stremioAddonUrl
    )
}

@Serializable
data class LocalWatchProgressRecord(
    val mediaId: String,
    val title: String,
    val category: String = MediaCategory.MOVIE.name,
    val posterUrl: String = "",
    val streamUrl: String = "",
    val subtitle: String = "",
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val imdbId: String = "",
    val stremioType: String = "movie",
    val stremioAddonUrl: String = "",
    val episodeId: String = "",
    val updatedAtMs: Long = 0L
) {
    fun toWatchProgress(): WatchProgress = WatchProgress(
        id = mediaId,
        mediaId = mediaId,
        title = title,
        category = category,
        posterUrl = posterUrl,
        streamUrl = streamUrl,
        positionMs = positionMs,
        durationMs = durationMs,
        createdAt = Timestamp(updatedAtMs / 1000L, 0),
        updatedAt = Timestamp(updatedAtMs / 1000L, 0)
    )
}

@Serializable
data class LocalSourceRecord(
    val id: String,
    val name: String,
    val sourceType: String = SourceType.M3U_URL.name,
    val url: String,
    val channelCount: Long = 1L,
    val createdAtMs: Long = 0L
) {
    fun toMediaSourceConfig(): MediaSourceConfig = MediaSourceConfig(
        id = id,
        name = name,
        sourceType = sourceType,
        url = url,
        channelCount = channelCount,
        createdAt = Timestamp(createdAtMs / 1000L, 0),
        updatedAt = Timestamp(createdAtMs / 1000L, 0)
    )
}

enum class WatchNowBehavior(val label: String) {
    ASK("Ask (Auto / Manual)"),
    AUTO_PLAY("Auto Play"),
    MANUAL_SELECT("Manual Source Picker");

    companion object {
        fun fromRaw(raw: String?): WatchNowBehavior =
            entries.firstOrNull { it.name == raw } ?: ASK
    }
}

@Serializable
data class CineDropSettings(
    val preferExternalPlayer: Boolean = false,
    val preferredSubtitleLang: String = "eng",
    val torrentServerUrl: String = "",
    val watchNowBehavior: String = WatchNowBehavior.ASK.name
) {
    val resolvedWatchNowBehavior: WatchNowBehavior
        get() = WatchNowBehavior.fromRaw(watchNowBehavior)
}

@Serializable
data class CineDropBackupPayload(
    val formatVersion: Int = 1,
    val appName: String = "CineDrop",
    val appVersion: String = "1.0.0",
    val exportedAtEpochMs: Long = System.currentTimeMillis(),
    val addons: List<SavedStremioAddonRecord> = emptyList(),
    val watchlist: List<LocalMediaRecord> = emptyList(),
    val favorites: List<LocalMediaRecord> = emptyList(),
    val watchProgress: List<LocalWatchProgressRecord> = emptyList(),
    val sources: List<LocalSourceRecord> = emptyList(),
    val settings: CineDropSettings = CineDropSettings()
)

data class CineDropBackupSummary(
    val addonsCount: Int,
    val watchlistCount: Int,
    val favoritesCount: Int,
    val progressCount: Int,
    val sourcesCount: Int
)

interface CineDropLocalStorage : StremioAddonStorage {
    fun loadWatchlist(): List<LocalMediaRecord>
    fun saveWatchlist(items: List<LocalMediaRecord>)
    fun loadFavorites(): List<LocalMediaRecord>
    fun saveFavorites(items: List<LocalMediaRecord>)
    fun loadWatchProgress(): List<LocalWatchProgressRecord>
    fun saveWatchProgressList(items: List<LocalWatchProgressRecord>)
    fun loadSources(): List<LocalSourceRecord>
    fun saveSources(items: List<LocalSourceRecord>)
    fun loadSettings(): CineDropSettings
    fun saveSettings(settings: CineDropSettings)
    fun exportBackupJson(): String
    fun restoreBackupJson(rawJson: String): Result<CineDropBackupSummary>
}

class InMemoryCineDropStore : CineDropLocalStorage {
    private val addonDelegate = InMemoryStremioAddonStore()
    private val watchlist = mutableListOf<LocalMediaRecord>()
    private val favorites = mutableListOf<LocalMediaRecord>()
    private val progress = mutableListOf<LocalWatchProgressRecord>()
    private val sources = mutableListOf<LocalSourceRecord>()
    private var settings = CineDropSettings()
    private val prettyJson = Json { prettyPrint = true; ignoreUnknownKeys = true; encodeDefaults = true }

    override fun hasSeededDefaults(): Boolean = addonDelegate.hasSeededDefaults()
    override fun markDefaultsSeeded() = addonDelegate.markDefaultsSeeded()
    override fun seedVersion(): Int = addonDelegate.seedVersion()
    override fun markSeedVersion(version: Int) = addonDelegate.markSeedVersion(version)
    override fun loadAddons(): List<SavedStremioAddonRecord> = addonDelegate.loadAddons()
    override fun saveAddons(records: List<SavedStremioAddonRecord>) = addonDelegate.saveAddons(records)
    override fun saveMediaHint(hint: StremioMediaHint) = addonDelegate.saveMediaHint(hint)
    override fun getMediaHint(mediaId: String): StremioMediaHint? = addonDelegate.getMediaHint(mediaId)

    override fun loadWatchlist(): List<LocalMediaRecord> = watchlist.toList()
    override fun saveWatchlist(items: List<LocalMediaRecord>) {
        watchlist.clear()
        watchlist.addAll(items.distinctBy { it.mediaId })
    }

    override fun loadFavorites(): List<LocalMediaRecord> = favorites.toList()
    override fun saveFavorites(items: List<LocalMediaRecord>) {
        favorites.clear()
        favorites.addAll(items.distinctBy { it.mediaId })
    }

    override fun loadWatchProgress(): List<LocalWatchProgressRecord> = progress.toList()
    override fun saveWatchProgressList(items: List<LocalWatchProgressRecord>) {
        progress.clear()
        progress.addAll(items.distinctBy { it.mediaId })
    }

    override fun loadSources(): List<LocalSourceRecord> = sources.toList()
    override fun saveSources(items: List<LocalSourceRecord>) {
        sources.clear()
        sources.addAll(items.distinctBy { it.id })
    }

    override fun loadSettings(): CineDropSettings = settings
    override fun saveSettings(settings: CineDropSettings) {
        this.settings = settings
    }

    override fun exportBackupJson(): String {
        val payload = CineDropBackupPayload(
            addons = loadAddons(),
            watchlist = loadWatchlist(),
            favorites = loadFavorites(),
            watchProgress = loadWatchProgress(),
            sources = loadSources(),
            settings = loadSettings()
        )
        return prettyJson.encodeToString(payload)
    }

    override fun restoreBackupJson(rawJson: String): Result<CineDropBackupSummary> = runCatching {
        val payload = prettyJson.decodeFromString<CineDropBackupPayload>(rawJson.trim())
        if (payload.formatVersion <= 0) error("Invalid CineDrop backup version")
        saveAddons(payload.addons)
        if (payload.addons.isNotEmpty()) markDefaultsSeeded()
        saveWatchlist(payload.watchlist)
        saveFavorites(payload.favorites)
        saveWatchProgressList(payload.watchProgress)
        saveSources(payload.sources)
        saveSettings(payload.settings)
        (payload.watchlist + payload.favorites).forEach { rec ->
            if (rec.imdbId.isNotBlank()) {
                saveMediaHint(StremioMediaHint(rec.mediaId, rec.imdbId, rec.stremioType, rec.stremioAddonUrl))
            }
        }
        CineDropBackupSummary(
            addonsCount = payload.addons.size,
            watchlistCount = payload.watchlist.size,
            favoritesCount = payload.favorites.size,
            progressCount = payload.watchProgress.size,
            sourcesCount = payload.sources.size
        )
    }
}

class SharedPreferencesCineDropStore(
    context: Context,
    profileKey: String = "local_default"
) : CineDropLocalStorage {
    private val addonDelegate = SharedPreferencesStremioAddonStore(context, profileKey)
    private val prefs = context.applicationContext.getSharedPreferences(
        "cinedrop_local_${profileKey.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")}",
        Context.MODE_PRIVATE
    )
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val prettyJson = Json { prettyPrint = true; ignoreUnknownKeys = true; encodeDefaults = true }

    override fun hasSeededDefaults(): Boolean = addonDelegate.hasSeededDefaults()
    override fun markDefaultsSeeded() = addonDelegate.markDefaultsSeeded()
    override fun seedVersion(): Int = addonDelegate.seedVersion()
    override fun markSeedVersion(version: Int) = addonDelegate.markSeedVersion(version)
    override fun loadAddons(): List<SavedStremioAddonRecord> = addonDelegate.loadAddons()
    override fun saveAddons(records: List<SavedStremioAddonRecord>) = addonDelegate.saveAddons(records)
    override fun saveMediaHint(hint: StremioMediaHint) = addonDelegate.saveMediaHint(hint)
    override fun getMediaHint(mediaId: String): StremioMediaHint? = addonDelegate.getMediaHint(mediaId)

    override fun loadWatchlist(): List<LocalMediaRecord> =
        decodeList(prefs.getString(KEY_WATCHLIST, null))

    override fun saveWatchlist(items: List<LocalMediaRecord>) {
        prefs.edit().putString(KEY_WATCHLIST, json.encodeToString(items.distinctBy { it.mediaId })).apply()
    }

    override fun loadFavorites(): List<LocalMediaRecord> =
        decodeList(prefs.getString(KEY_FAVORITES, null))

    override fun saveFavorites(items: List<LocalMediaRecord>) {
        prefs.edit().putString(KEY_FAVORITES, json.encodeToString(items.distinctBy { it.mediaId })).apply()
    }

    override fun loadWatchProgress(): List<LocalWatchProgressRecord> =
        decodeList(prefs.getString(KEY_PROGRESS, null))

    override fun saveWatchProgressList(items: List<LocalWatchProgressRecord>) {
        prefs.edit().putString(KEY_PROGRESS, json.encodeToString(items.distinctBy { it.mediaId })).apply()
    }

    override fun loadSources(): List<LocalSourceRecord> =
        decodeList(prefs.getString(KEY_SOURCES, null))

    override fun saveSources(items: List<LocalSourceRecord>) {
        prefs.edit().putString(KEY_SOURCES, json.encodeToString(items.distinctBy { it.id })).apply()
    }

    override fun loadSettings(): CineDropSettings {
        val raw = prefs.getString(KEY_SETTINGS, null).orEmpty()
        if (raw.isBlank()) return CineDropSettings()
        return runCatching { json.decodeFromString<CineDropSettings>(raw) }.getOrDefault(CineDropSettings())
    }

    override fun saveSettings(settings: CineDropSettings) {
        prefs.edit().putString(KEY_SETTINGS, json.encodeToString(settings)).apply()
    }

    override fun exportBackupJson(): String {
        val payload = CineDropBackupPayload(
            addons = loadAddons(),
            watchlist = loadWatchlist(),
            favorites = loadFavorites(),
            watchProgress = loadWatchProgress(),
            sources = loadSources(),
            settings = loadSettings()
        )
        return prettyJson.encodeToString(payload)
    }

    override fun restoreBackupJson(rawJson: String): Result<CineDropBackupSummary> = runCatching {
        val payload = prettyJson.decodeFromString<CineDropBackupPayload>(rawJson.trim())
        if (payload.formatVersion <= 0) error("Invalid CineDrop backup format")
        saveAddons(payload.addons)
        if (payload.addons.isNotEmpty()) markDefaultsSeeded()
        saveWatchlist(payload.watchlist)
        saveFavorites(payload.favorites)
        saveWatchProgressList(payload.watchProgress)
        saveSources(payload.sources)
        saveSettings(payload.settings)
        (payload.watchlist + payload.favorites).forEach { rec ->
            if (rec.imdbId.isNotBlank()) {
                saveMediaHint(StremioMediaHint(rec.mediaId, rec.imdbId, rec.stremioType, rec.stremioAddonUrl))
            }
        }
        CineDropBackupSummary(
            addonsCount = payload.addons.size,
            watchlistCount = payload.watchlist.size,
            favoritesCount = payload.favorites.size,
            progressCount = payload.watchProgress.size,
            sourcesCount = payload.sources.size
        )
    }

    private inline fun <reified T> decodeList(raw: String?): List<T> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<T>>(raw) }.getOrDefault(emptyList())
    }

    private companion object {
        const val KEY_WATCHLIST = "cinedrop_watchlist"
        const val KEY_FAVORITES = "cinedrop_favorites"
        const val KEY_PROGRESS = "cinedrop_watch_progress"
        const val KEY_SOURCES = "cinedrop_custom_sources"
        const val KEY_SETTINGS = "cinedrop_settings"
    }
}
