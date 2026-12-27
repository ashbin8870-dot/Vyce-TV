package com.cinedrop.app.data.remote

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class SavedStremioAddonRecord(
    val manifestUrl: String,
    val name: String = "",
    val enabled: Boolean = true
)

@Serializable
data class StremioMediaHint(
    val mediaId: String,
    val imdbId: String,
    val stremioType: String,
    val stremioAddonUrl: String = ""
)

interface StremioAddonStorage {
    fun hasSeededDefaults(): Boolean
    fun markDefaultsSeeded()
    fun loadAddons(): List<SavedStremioAddonRecord>
    fun saveAddons(records: List<SavedStremioAddonRecord>)
    fun saveMediaHint(hint: StremioMediaHint)
    fun getMediaHint(mediaId: String): StremioMediaHint?
}

class InMemoryStremioAddonStore : StremioAddonStorage {
    private var seeded = false
    private val addons = mutableListOf<SavedStremioAddonRecord>()
    private val hints = mutableMapOf<String, StremioMediaHint>()

    override fun hasSeededDefaults(): Boolean = seeded

    override fun markDefaultsSeeded() {
        seeded = true
    }

    override fun loadAddons(): List<SavedStremioAddonRecord> = addons.toList()

    override fun saveAddons(records: List<SavedStremioAddonRecord>) {
        addons.clear()
        addons.addAll(records.distinctBy { it.manifestUrl })
    }

    override fun saveMediaHint(hint: StremioMediaHint) {
        hints[hint.mediaId] = hint
    }

    override fun getMediaHint(mediaId: String): StremioMediaHint? = hints[mediaId]
}

class SharedPreferencesStremioAddonStore(
    context: Context,
    userId: String
) : StremioAddonStorage {
    private val prefs = context.applicationContext.getSharedPreferences(
        "cinedrop_stremio_${userId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")}",
        Context.MODE_PRIVATE
    )
    private val json = Json { ignoreUnknownKeys = true }

    override fun hasSeededDefaults(): Boolean = prefs.getBoolean(KEY_SEEDED, false)

    override fun markDefaultsSeeded() {
        prefs.edit().putBoolean(KEY_SEEDED, true).apply()
    }

    override fun loadAddons(): List<SavedStremioAddonRecord> {
        val raw = prefs.getString(KEY_ADDONS, null).orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            json.decodeFromString<List<SavedStremioAddonRecord>>(raw)
        }.getOrDefault(emptyList())
    }

    override fun saveAddons(records: List<SavedStremioAddonRecord>) {
        val encoded = json.encodeToString(records.distinctBy { it.manifestUrl })
        prefs.edit().putString(KEY_ADDONS, encoded).apply()
    }

    override fun saveMediaHint(hint: StremioMediaHint) {
        val current = loadAllHints().toMutableMap()
        current[hint.mediaId] = hint
        // Keep bounded cache of recent media hints
        val trimmed = if (current.size > 200) {
            current.entries.toList().takeLast(200).associate { it.key to it.value }
        } else {
            current
        }
        prefs.edit().putString(KEY_HINTS, json.encodeToString(trimmed)).apply()
    }

    override fun getMediaHint(mediaId: String): StremioMediaHint? = loadAllHints()[mediaId]

    private fun loadAllHints(): Map<String, StremioMediaHint> {
        val raw = prefs.getString(KEY_HINTS, null).orEmpty()
        if (raw.isBlank()) return emptyMap()
        return runCatching {
            json.decodeFromString<Map<String, StremioMediaHint>>(raw)
        }.getOrDefault(emptyMap())
    }

    private companion object {
        const val KEY_SEEDED = "defaults_seeded"
        const val KEY_ADDONS = "saved_stremio_addons"
        const val KEY_HINTS = "stremio_media_hints"
    }
}
