package com.cinedrop.app.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cinedrop.app.data.firebase.VyseRepository
import com.cinedrop.app.data.model.M3uChannel
import com.cinedrop.app.data.model.MediaCategory
import com.cinedrop.app.data.model.MediaItemUi
import com.cinedrop.app.data.model.MediaSourceConfig
import com.cinedrop.app.data.model.PartyMessage
import com.cinedrop.app.data.model.PlaybackState
import com.cinedrop.app.data.model.SourceType
import com.cinedrop.app.data.model.StreamKind
import com.cinedrop.app.data.model.StreamOption
import com.cinedrop.app.data.model.StremioMetaDetails
import com.cinedrop.app.data.model.StremioSubtitleTrack
import com.cinedrop.app.data.model.StremioVideoItem
import com.cinedrop.app.data.model.UiState
import com.cinedrop.app.data.model.WatchParty
import com.cinedrop.app.data.model.WatchProgress
import com.cinedrop.app.data.model.WatchlistItem
import com.cinedrop.app.data.remote.CineDropLocalStorage
import com.cinedrop.app.data.remote.CineDropSettings
import com.cinedrop.app.data.remote.CuratedCatalog
import com.cinedrop.app.data.remote.InMemoryCineDropStore
import com.cinedrop.app.data.remote.LocalMediaRecord
import com.cinedrop.app.data.remote.LocalSourceRecord
import com.cinedrop.app.data.remote.LocalWatchProgressRecord
import com.cinedrop.app.data.remote.M3uParser
import com.cinedrop.app.data.remote.MagnetParser
import com.cinedrop.app.data.remote.SavedStremioAddonRecord
import com.cinedrop.app.data.remote.StremioAddonCatalogEntry
import com.cinedrop.app.data.remote.StremioAddonStorage
import com.cinedrop.app.data.remote.StremioAddonStreamResult
import com.cinedrop.app.data.remote.StremioManifest
import com.cinedrop.app.data.remote.StremioMediaHint
import com.cinedrop.app.data.remote.StremioService
import com.cinedrop.app.data.remote.TorrentSessionStatus
import com.cinedrop.app.data.remote.TorrentStreamEngine
import com.cinedrop.app.data.remote.WatchNowBehavior
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class PlaybackRequest(
    val mediaId: String,
    val title: String,
    val subtitle: String,
    val streamUrl: String,
    val posterUrl: String,
    val category: MediaCategory,
    val streamKind: StreamKind = StreamKind.DIRECT_VIDEO,
    val isLive: Boolean = false,
    val initialPositionMs: Long = 0L,
    val partyId: String? = null,
    val httpHeaders: Map<String, String> = emptyMap(),
    val subtitles: List<StremioSubtitleTrack> = emptyList(),
    val imdbId: String = "",
    val stremioType: String = "movie",
    val stremioAddonUrl: String = "",
    val episodeId: String = "",
    val nextEpisode: StremioVideoItem? = null,
    val sourceItem: MediaItemUi? = null,
    val fallbackStreams: List<StreamOption> = emptyList()
)

data class ExternalPlayerRequest(
    val title: String,
    val url: String,
    val mimeType: String = "video/*",
    val httpHeaders: Map<String, String> = emptyMap()
)

data class InstalledStremioAddon(
    val manifestUrl: String,
    val name: String,
    val manifest: StremioManifest? = null,
    val enabled: Boolean = true,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val sourceId: String? = null,
    val isBuiltInDefault: Boolean = false
)

data class StremioCatalogShelf(
    val key: String,
    val addonName: String,
    val addonManifestUrl: String,
    val catalogName: String,
    val catalogType: String,
    val items: List<MediaItemUi>
)

@OptIn(ExperimentalCoroutinesApi::class)
class VyseViewModel(
    private val repository: VyseRepository? = null,
    val currentUserId: String = "local_user",
    private val stremioService: StremioService = StremioService(),
    private val torrentEngine: TorrentStreamEngine = TorrentStreamEngine(),
    private val m3uParser: M3uParser = M3uParser(),
    private val localStore: CineDropLocalStorage = InMemoryCineDropStore()
) : ViewModel() {

    private companion object {
        const val TAG = "CineDropVM"
        const val STOP_TIMEOUT_MS = 5000L
        const val DEFAULT_CINEMETA_URL = "https://v3-cinemeta.strem.io/manifest.json"
        const val DEFAULT_PUBLIC_DOMAIN_URL = "https://caching.stremio.net/publicdomainmovies.now.sh/manifest.json"
        const val DEFAULT_OPENSUBTITLES_URL = "https://opensubtitles-v3.strem.io/manifest.json"
        const val MAX_FIRESTORE_SOURCE_URL_LEN = 1000
    }

    val openCinema: List<MediaItemUi> = CuratedCatalog.openCinemaFilms
    val openTorrents: List<MediaItemUi> = CuratedCatalog.openTorrentStreams
    val openHtmlStreams: List<MediaItemUi> = CuratedCatalog.openHtmlStreams

    private val _installedAddons = MutableStateFlow<List<InstalledStremioAddon>>(emptyList())
    val installedAddons: StateFlow<List<InstalledStremioAddon>> = _installedAddons.asStateFlow()

    private val _stremioAddons = MutableStateFlow<List<StremioManifest>>(emptyList())
    val stremioAddons: StateFlow<List<StremioManifest>> = _stremioAddons.asStateFlow()

    private val _stremioCatalogShelves = MutableStateFlow<List<StremioCatalogShelf>>(emptyList())
    val stremioCatalogShelves: StateFlow<List<StremioCatalogShelf>> = _stremioCatalogShelves.asStateFlow()

    private val _stremioCatalogState = MutableStateFlow<UiState<List<MediaItemUi>>>(UiState.Loading)
    val stremioCatalogState: StateFlow<UiState<List<MediaItemUi>>> = _stremioCatalogState.asStateFlow()

    private val _addonDirectoryState = MutableStateFlow<UiState<List<StremioAddonCatalogEntry>>>(UiState.Success(emptyList()))
    val addonDirectoryState: StateFlow<UiState<List<StremioAddonCatalogEntry>>> = _addonDirectoryState.asStateFlow()

    private val _detailMetaState = MutableStateFlow<UiState<StremioMetaDetails?>>(UiState.Success(null))
    val detailMetaState: StateFlow<UiState<StremioMetaDetails?>> = _detailMetaState.asStateFlow()

    private val _selectedEpisodeId = MutableStateFlow<String?>(null)
    val selectedEpisodeId: StateFlow<String?> = _selectedEpisodeId.asStateFlow()

    private val _detailStreamsState = MutableStateFlow<UiState<List<StreamOption>>>(UiState.Success(emptyList()))
    val detailStreamsState: StateFlow<UiState<List<StreamOption>>> = _detailStreamsState.asStateFlow()

    private val _detailAddonResults = MutableStateFlow<List<StremioAddonStreamResult>>(emptyList())
    val detailAddonResults: StateFlow<List<StremioAddonStreamResult>> = _detailAddonResults.asStateFlow()

    private val _detailSubtitles = MutableStateFlow<List<StremioSubtitleTrack>>(emptyList())
    val detailSubtitles: StateFlow<List<StremioSubtitleTrack>> = _detailSubtitles.asStateFlow()

    val torrentStatus: StateFlow<TorrentSessionStatus> = torrentEngine.status

    private val _settings = MutableStateFlow(localStore.loadSettings())
    val settings: StateFlow<CineDropSettings> = _settings.asStateFlow()

    private val _torrentServerUrl = MutableStateFlow(_settings.value.torrentServerUrl)
    val torrentServerUrl: StateFlow<String> = _torrentServerUrl.asStateFlow()

    private val _liveChannels = MutableStateFlow(CuratedCatalog.builtInLiveChannels)
    val liveChannels: StateFlow<List<M3uChannel>> = _liveChannels.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedCategory = MutableStateFlow<MediaCategory?>(null)
    val selectedCategory: StateFlow<MediaCategory?> = _selectedCategory.asStateFlow()

    private val _selectedDetail = MutableStateFlow<MediaItemUi?>(null)
    val selectedDetail: StateFlow<MediaItemUi?> = _selectedDetail.asStateFlow()

    private val _playbackRequest = MutableStateFlow<PlaybackRequest?>(null)
    val playbackRequest: StateFlow<PlaybackRequest?> = _playbackRequest.asStateFlow()

    private val _externalLaunchRequest = MutableStateFlow<ExternalPlayerRequest?>(null)
    val externalLaunchRequest: StateFlow<ExternalPlayerRequest?> = _externalLaunchRequest.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _isImportingM3u = MutableStateFlow(false)
    val isImportingM3u: StateFlow<Boolean> = _isImportingM3u.asStateFlow()

    private val _isInstallingAddon = MutableStateFlow(false)
    val isInstallingAddon: StateFlow<Boolean> = _isInstallingAddon.asStateFlow()

    private val _activePartyId = MutableStateFlow<String?>(null)
    val activePartyId: StateFlow<String?> = _activePartyId.asStateFlow()

    // Local-first reactive library & progress states
    private val _watchlistState = MutableStateFlow<UiState<List<WatchlistItem>>>(
        UiState.Success(localStore.loadWatchlist().map { it.toWatchlistItem() })
    )
    val watchlistState: StateFlow<UiState<List<WatchlistItem>>> = _watchlistState.asStateFlow()

    private val _favoritesState = MutableStateFlow<UiState<List<LocalMediaRecord>>>(
        UiState.Success(localStore.loadFavorites())
    )
    val favoritesState: StateFlow<UiState<List<LocalMediaRecord>>> = _favoritesState.asStateFlow()

    private val _watchProgressState = MutableStateFlow<UiState<List<WatchProgress>>>(
        UiState.Success(localStore.loadWatchProgress().sortedByDescending { it.updatedAtMs }.map { it.toWatchProgress() })
    )
    val watchProgressState: StateFlow<UiState<List<WatchProgress>>> = _watchProgressState.asStateFlow()

    private val _sourcesState = MutableStateFlow<UiState<List<MediaSourceConfig>>>(
        UiState.Success(localStore.loadSources().map { it.toMediaSourceConfig() })
    )
    val sourcesState: StateFlow<UiState<List<MediaSourceConfig>>> = _sourcesState.asStateFlow()

    val myPartiesState: StateFlow<UiState<List<WatchParty>>> =
        if (repository == null) {
            MutableStateFlow(UiState.Success(emptyList()))
        } else {
            repository.observeMyWatchParties(currentUserId)
                .toUiStateFlow("Failed to load watch parties")
        }

    val activePartyState: StateFlow<UiState<WatchParty?>> =
        if (repository == null) {
            MutableStateFlow(UiState.Success(null))
        } else {
            _activePartyId.flatMapLatest { id ->
                if (id.isNullOrBlank()) flowOf(UiState.Success(null))
                else repository.observeParty(id).map<WatchParty?, UiState<WatchParty?>> { UiState.Success(it) }
                    .catch { error ->
                        val firestoreError = unwrapFirestoreError(error)
                        if (firestoreError == null && error is CancellationException) throw error
                        emit(UiState.Error((firestoreError ?: error).message ?: "Party sync error"))
                    }
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Success(null))
        }

    val activePartyMessagesState: StateFlow<UiState<List<PartyMessage>>> =
        if (repository == null) {
            MutableStateFlow(UiState.Success(emptyList()))
        } else {
            _activePartyId.flatMapLatest { id ->
                if (id.isNullOrBlank()) flowOf(UiState.Success(emptyList()))
                else repository.observePartyMessages(id, currentUserId).toUiStateFlow("Chat sync error")
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Success(emptyList()))
        }

    private val knownRemoteSourceUrls = mutableSetOf<String>()
    private var catalogRefreshJob: Job? = null
    private var detailResolutionJob: Job? = null
    private var autoPlayJob: Job? = null

    init {
        if (_settings.value.torrentServerUrl.isNotBlank()) {
            torrentEngine.configureExternalServerUrl(_settings.value.torrentServerUrl)
        }
        viewModelScope.launch {
            repository?.ensureUserProfile()
        }
        viewModelScope.launch {
            loadDefaultAndSavedAddons()
        }
        if (repository != null) {
            viewModelScope.launch {
                repository.observeSources(currentUserId)
                    .catch { err -> Log.w(TAG, "Optional cloud sources sync skipped", err) }
                    .collect { cloudSources ->
                        syncAddonsFromCloudSources(cloudSources)
                    }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        torrentEngine.stopSession()
    }

    private fun refreshLocalLibraryFlows() {
        _watchlistState.value = UiState.Success(
            localStore.loadWatchlist().sortedByDescending { it.updatedAtMs }.map { it.toWatchlistItem() }
        )
        _favoritesState.value = UiState.Success(
            localStore.loadFavorites().sortedByDescending { it.updatedAtMs }
        )
        _watchProgressState.value = UiState.Success(
            localStore.loadWatchProgress().sortedByDescending { it.updatedAtMs }.map { it.toWatchProgress() }
        )
        _sourcesState.value = UiState.Success(
            localStore.loadSources().sortedByDescending { it.createdAtMs }.map { it.toMediaSourceConfig() }
        )
        _settings.value = localStore.loadSettings()
        _torrentServerUrl.value = _settings.value.torrentServerUrl
        torrentEngine.configureExternalServerUrl(_settings.value.torrentServerUrl)
    }

    private suspend fun loadDefaultAndSavedAddons() {
        _stremioCatalogState.value = UiState.Loading
        val savedRecords = localStore.loadAddons().toMutableList()
        val seedVer = localStore.seedVersion()
        if (seedVer < StremioAddonStorage.LATEST_SEED_VERSION) {
            val defaultEntries = listOf(
                SavedStremioAddonRecord(manifestUrl = DEFAULT_CINEMETA_URL, name = "Cinemeta", enabled = true),
                SavedStremioAddonRecord(manifestUrl = DEFAULT_PUBLIC_DOMAIN_URL, name = "Public Domain Movies", enabled = true),
                SavedStremioAddonRecord(manifestUrl = DEFAULT_OPENSUBTITLES_URL, name = "OpenSubtitles v3", enabled = true)
            )
            defaultEntries.forEach { def ->
                if (savedRecords.none { it.manifestUrl == def.manifestUrl }) {
                    savedRecords.add(def)
                }
            }
            localStore.saveAddons(savedRecords)
            localStore.markSeedVersion(StremioAddonStorage.LATEST_SEED_VERSION)
        }

        if (savedRecords.isEmpty()) {
            _installedAddons.value = emptyList()
            _stremioAddons.value = emptyList()
            _stremioCatalogShelves.value = emptyList()
            _stremioCatalogState.value = UiState.Success(emptyList())
            return
        }

        _installedAddons.value = savedRecords.map { rec ->
            InstalledStremioAddon(
                manifestUrl = rec.manifestUrl,
                name = rec.name.ifBlank { rec.manifestUrl },
                enabled = rec.enabled,
                isLoading = rec.enabled,
                isBuiltInDefault = rec.manifestUrl == DEFAULT_CINEMETA_URL ||
                    rec.manifestUrl == DEFAULT_PUBLIC_DOMAIN_URL ||
                    rec.manifestUrl == DEFAULT_OPENSUBTITLES_URL
            )
        }

        val enabledRecords = savedRecords.filter { it.enabled }
        if (enabledRecords.isEmpty()) {
            syncManifestListFromInstalled()
            _stremioCatalogShelves.value = emptyList()
            _stremioCatalogState.value = UiState.Success(emptyList())
            return
        }

        coroutineScope {
            enabledRecords.map { rec ->
                async { fetchAndUpdateInstalledAddon(rec.manifestUrl) }
            }.awaitAll()
        }

        refreshRemoteCatalog()
    }

    private suspend fun syncAddonsFromCloudSources(sources: List<MediaSourceConfig>) {
        val stremioSources = sources.filter { it.sourceType == SourceType.STREMIO_ADDON.name }
        val byNormalizedUrl = stremioSources.associateBy { stremioService.normalizeAddonUrls(it.url).second }

        val updatedExisting = _installedAddons.value.map { addon ->
            val matchedSource = byNormalizedUrl[addon.manifestUrl]
            if (matchedSource != null && addon.sourceId != matchedSource.id) {
                addon.copy(sourceId = matchedSource.id)
            } else {
                addon
            }
        }
        _installedAddons.value = updatedExisting

        val newRemoteEntries = byNormalizedUrl.filterKeys { url ->
            url !in knownRemoteSourceUrls && updatedExisting.none { it.manifestUrl == url }
        }
        knownRemoteSourceUrls.addAll(byNormalizedUrl.keys)

        if (newRemoteEntries.isNotEmpty()) {
            val addedPlaceholders = newRemoteEntries.map { (normalizedUrl, src) ->
                InstalledStremioAddon(
                    manifestUrl = normalizedUrl,
                    name = src.name.ifBlank { normalizedUrl },
                    enabled = true,
                    isLoading = true,
                    sourceId = src.id,
                    isBuiltInDefault = normalizedUrl == DEFAULT_CINEMETA_URL
                )
            }
            _installedAddons.value = _installedAddons.value + addedPlaceholders
            persistInstalledAddons()

            coroutineScope {
                newRemoteEntries.keys.map { url ->
                    async { fetchAndUpdateInstalledAddon(url) }
                }.awaitAll()
            }
            refreshRemoteCatalog()
        }
    }

    private suspend fun fetchAndUpdateInstalledAddon(manifestUrl: String): Result<StremioManifest> {
        updateInstalledAddon(manifestUrl) { it.copy(isLoading = true, errorMessage = null) }
        val result = stremioService.fetchManifest(manifestUrl)
        result.onSuccess { manifest ->
            updateInstalledAddon(manifestUrl) { existing ->
                existing.copy(
                    manifestUrl = manifest.manifestUrl,
                    name = manifest.name,
                    manifest = manifest,
                    isLoading = false,
                    errorMessage = null
                )
            }
            persistInstalledAddons()
        }.onFailure { err ->
            updateInstalledAddon(manifestUrl) { existing ->
                existing.copy(
                    isLoading = false,
                    errorMessage = err.message ?: "Unable to reach addon manifest"
                )
            }
        }
        syncManifestListFromInstalled()
        return result
    }

    private fun updateInstalledAddon(
        manifestUrl: String,
        transform: (InstalledStremioAddon) -> InstalledStremioAddon
    ) {
        _installedAddons.value = _installedAddons.value.map { addon ->
            if (addon.manifestUrl == manifestUrl) transform(addon) else addon
        }
    }

    private fun syncManifestListFromInstalled() {
        _stremioAddons.value = _installedAddons.value
            .filter { it.enabled && it.manifest != null }
            .mapNotNull { it.manifest }
    }

    private fun persistInstalledAddons() {
        localStore.saveAddons(
            _installedAddons.value.map {
                SavedStremioAddonRecord(
                    manifestUrl = it.manifestUrl,
                    name = it.name,
                    enabled = it.enabled
                )
            }
        )
    }

    private fun <T> Flow<T>.toUiStateFlow(fallbackMessage: String): StateFlow<UiState<T>> =
        map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = unwrapFirestoreError(error)
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, fallbackMessage, rootError)
                emit(UiState.Error(rootError.message ?: fallbackMessage))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading
            )

    private fun unwrapFirestoreError(error: Throwable): FirebaseFirestoreException? =
        generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()

    fun refreshRemoteCatalog(query: String = _searchQuery.value) {
        catalogRefreshJob?.cancel()
        catalogRefreshJob = viewModelScope.launch {
            val missingManifestUrls = _installedAddons.value
                .filter { it.enabled && it.manifest == null }
                .map { it.manifestUrl }
            if (missingManifestUrls.isNotEmpty()) {
                coroutineScope {
                    missingManifestUrls.map { url ->
                        async { fetchAndUpdateInstalledAddon(url) }
                    }.awaitAll()
                }
            }

            val addons = _stremioAddons.value
            if (addons.isEmpty()) {
                _stremioCatalogShelves.value = emptyList()
                _stremioCatalogState.value = UiState.Success(emptyList())
                return@launch
            }

            if (_stremioCatalogShelves.value.isEmpty() || query.isNotBlank()) {
                _stremioCatalogState.value = UiState.Loading
            }

            val tasks = addons.flatMap { addon ->
                val catalogsToQuery = if (query.isNotBlank()) {
                    addon.catalogs.filter { it.supportsSearch }.ifEmpty { addon.catalogs.take(2) }
                } else {
                    addon.catalogs.filterNot { it.isSearchOnly }
                }
                catalogsToQuery.map { catalog -> addon to catalog }
            }

            if (tasks.isEmpty()) {
                _stremioCatalogShelves.value = emptyList()
                _stremioCatalogState.value = UiState.Success(emptyList())
                return@launch
            }

            val mutex = Mutex()
            val orderedResults = arrayOfNulls<StremioCatalogShelf>(tasks.size)
            var lastError: String? = null

            coroutineScope {
                tasks.mapIndexed { idx, (addon, catalog) ->
                    async {
                        val res = if (query.isNotBlank() && !catalog.supportsSearch) {
                            stremioService.fetchCatalog(addon, catalog, "").map { items ->
                                items.filter {
                                    it.title.contains(query, ignoreCase = true) ||
                                        it.genres.any { g -> g.contains(query, ignoreCase = true) }
                                }
                            }
                        } else {
                            stremioService.fetchCatalog(addon, catalog, query)
                        }
                        res.onSuccess { items ->
                            val cleanItems = items.distinctBy { it.id }.take(50)
                            if (cleanItems.isNotEmpty()) {
                                val shelf = StremioCatalogShelf(
                                    key = "${addon.manifestUrl}_${catalog.type}_${catalog.id}_${catalog.name}_$idx",
                                    addonName = addon.name,
                                    addonManifestUrl = addon.manifestUrl,
                                    catalogName = catalog.name,
                                    catalogType = catalog.type,
                                    items = cleanItems
                                )
                                mutex.withLock {
                                    orderedResults[idx] = shelf
                                    val snapshot = orderedResults.filterNotNull()
                                    _stremioCatalogShelves.value = snapshot
                                    _stremioCatalogState.value = UiState.Success(snapshot.flatMap { it.items }.distinctBy { it.id })
                                }
                            }
                        }.onFailure { err ->
                            mutex.withLock { lastError = err.message }
                        }
                    }
                }.awaitAll()
            }

            val finalShelves = orderedResults.filterNotNull()
            _stremioCatalogShelves.value = finalShelves
            val combined = finalShelves.flatMap { it.items }.distinctBy { it.id }
            if (combined.isNotEmpty()) {
                _stremioCatalogState.value = UiState.Success(combined)
            } else if (lastError != null && finalShelves.isEmpty()) {
                _stremioCatalogState.value = UiState.Error(lastError!!)
            } else {
                _stremioCatalogState.value = UiState.Success(emptyList())
            }
        }
    }

    fun installStremioAddon(rawUrl: String) {
        importStremioAddons(rawUrl)
    }

    fun importStremioAddons(rawInput: String) {
        val urls = stremioService.extractAddonImportUrls(rawInput)
        if (urls.isEmpty()) {
            _statusMessage.value = "Enter a Stremio addon manifest URL, stremio:// link, or addons JSON"
            return
        }

        viewModelScope.launch {
            _isInstallingAddon.value = true
            var installedCount = 0
            var updatedCount = 0
            var failedCount = 0
            var lastName = ""
            var lastError = ""

            val existingLocalSources = localStore.loadSources().toMutableList()

            for (normalizedUrl in urls) {
                stremioService.fetchManifest(normalizedUrl)
                    .onSuccess { manifest ->
                        lastName = manifest.name
                        val existingAddon = _installedAddons.value.firstOrNull {
                            it.manifestUrl == manifest.manifestUrl
                        }
                        if (existingAddon != null) {
                            updatedCount++
                            updateInstalledAddon(manifest.manifestUrl) {
                                it.copy(
                                    name = manifest.name,
                                    manifest = manifest,
                                    enabled = true,
                                    isLoading = false,
                                    errorMessage = null
                                )
                            }
                        } else {
                            installedCount++
                            _installedAddons.value = _installedAddons.value + InstalledStremioAddon(
                                manifestUrl = manifest.manifestUrl,
                                name = manifest.name,
                                manifest = manifest,
                                enabled = true,
                                isLoading = false,
                                isBuiltInDefault = manifest.manifestUrl == DEFAULT_CINEMETA_URL
                            )
                        }

                        if (existingLocalSources.none {
                                it.sourceType == SourceType.STREMIO_ADDON.name &&
                                    stremioService.normalizeAddonUrls(it.url).second == manifest.manifestUrl
                            }
                        ) {
                            existingLocalSources.add(
                                LocalSourceRecord(
                                    id = "addon_${manifest.manifestUrl.hashCode().toUInt()}",
                                    name = manifest.name,
                                    sourceType = SourceType.STREMIO_ADDON.name,
                                    url = manifest.manifestUrl,
                                    channelCount = manifest.catalogs.size.toLong(),
                                    createdAtMs = System.currentTimeMillis()
                                )
                            )
                        }

                        knownRemoteSourceUrls.add(manifest.manifestUrl)
                        if (repository != null && manifest.manifestUrl.length <= MAX_FIRESTORE_SOURCE_URL_LEN) {
                            runCatching {
                                repository.addSource(
                                    name = manifest.name,
                                    sourceType = SourceType.STREMIO_ADDON,
                                    url = manifest.manifestUrl,
                                    channelCount = manifest.catalogs.size
                                )
                            }
                        }
                    }
                    .onFailure { err ->
                        failedCount++
                        lastError = err.message ?: "Could not load manifest.json"
                    }
            }

            localStore.saveSources(existingLocalSources)
            persistInstalledAddons()
            syncManifestListFromInstalled()
            refreshLocalLibraryFlows()

            if (installedCount > 0 || updatedCount > 0) {
                refreshRemoteCatalog()
                _selectedDetail.value?.let { activeItem ->
                    resolveDetailForItem(activeItem, _selectedEpisodeId.value)
                }
            }

            _statusMessage.value = when {
                urls.size == 1 && installedCount == 1 -> "Installed Stremio addon '$lastName'"
                urls.size == 1 && updatedCount == 1 -> "Refreshed Stremio addon '$lastName'"
                urls.size == 1 && failedCount == 1 -> lastError
                failedCount == 0 -> "Imported ${installedCount + updatedCount} Stremio addons"
                else -> "Imported ${installedCount + updatedCount} addons ($failedCount failed: $lastError)"
            }
            _isInstallingAddon.value = false
        }
    }

    fun toggleStremioAddon(manifestUrl: String, enabled: Boolean) {
        viewModelScope.launch {
            updateInstalledAddon(manifestUrl) { it.copy(enabled = enabled) }
            persistInstalledAddons()
            if (enabled) {
                val target = _installedAddons.value.firstOrNull { it.manifestUrl == manifestUrl }
                if (target?.manifest == null) {
                    fetchAndUpdateInstalledAddon(manifestUrl)
                }
            }
            syncManifestListFromInstalled()
            refreshRemoteCatalog()
            _selectedDetail.value?.let { activeItem ->
                resolveDetailForItem(activeItem, _selectedEpisodeId.value)
            }
        }
    }

    fun moveStremioAddon(manifestUrl: String, delta: Int) {
        val current = _installedAddons.value.toMutableList()
        val idx = current.indexOfFirst { it.manifestUrl == manifestUrl }
        val targetIdx = idx + delta
        if (idx < 0 || targetIdx !in current.indices) return
        val item = current.removeAt(idx)
        current.add(targetIdx, item)
        _installedAddons.value = current
        persistInstalledAddons()
        syncManifestListFromInstalled()
        refreshRemoteCatalog()
        _selectedDetail.value?.let { activeItem ->
            resolveDetailForItem(activeItem, _selectedEpisodeId.value)
        }
    }

    fun refreshStremioAddon(manifestUrl: String) {
        viewModelScope.launch {
            fetchAndUpdateInstalledAddon(manifestUrl)
                .onSuccess { manifest ->
                    _statusMessage.value = "Refreshed '${manifest.name}'"
                    refreshRemoteCatalog()
                }
                .onFailure { err ->
                    _statusMessage.value = err.message ?: "Could not refresh addon"
                }
        }
    }

    fun removeStremioAddon(manifestUrl: String) {
        viewModelScope.launch {
            val existing = _installedAddons.value.firstOrNull { it.manifestUrl == manifestUrl }
            _installedAddons.value = _installedAddons.value.filterNot { it.manifestUrl == manifestUrl }
            knownRemoteSourceUrls.remove(manifestUrl)
            persistInstalledAddons()
            localStore.saveSources(
                localStore.loadSources().filterNot {
                    it.sourceType == SourceType.STREMIO_ADDON.name &&
                        stremioService.normalizeAddonUrls(it.url).second == manifestUrl
                }
            )
            refreshLocalLibraryFlows()
            syncManifestListFromInstalled()
            refreshRemoteCatalog()
            _selectedDetail.value?.let { activeItem ->
                resolveDetailForItem(activeItem, _selectedEpisodeId.value)
            }

            val sourceIdToDelete = existing?.sourceId
            if (repository != null && !sourceIdToDelete.isNullOrBlank()) {
                runCatching { repository.deleteSource(sourceIdToDelete) }
            }
            _statusMessage.value = "Removed '${existing?.name ?: "Stremio addon"}'"
        }
    }

    fun loadAddonDirectory(catalogId: String = "community") {
        viewModelScope.launch {
            _addonDirectoryState.value = UiState.Loading
            val catalogAddons = _stremioAddons.value.filter { it.supportsResource("addon_catalog") }
            val providers = if (catalogAddons.isNotEmpty()) {
                catalogAddons
            } else {
                listOfNotNull(stremioService.fetchManifest(DEFAULT_CINEMETA_URL).getOrNull())
            }

            val entries = mutableListOf<StremioAddonCatalogEntry>()
            var lastError: String? = null
            for (provider in providers) {
                val defs = provider.addonCatalogs
                    .filter { it.type.equals("all", ignoreCase = true) || catalogId.isBlank() }
                    .filter { catalogId.isBlank() || it.id.equals(catalogId, ignoreCase = true) }
                    .ifEmpty { provider.addonCatalogs.take(2) }
                for (def in defs) {
                    stremioService.fetchAddonCatalog(provider, def)
                        .onSuccess { list -> entries.addAll(list) }
                        .onFailure { err -> lastError = err.message }
                }
            }

            val distinct = entries.distinctBy { it.transportUrl }
            if (distinct.isNotEmpty()) {
                _addonDirectoryState.value = UiState.Success(distinct)
            } else if (lastError != null) {
                _addonDirectoryState.value = UiState.Error(lastError)
            } else {
                _addonDirectoryState.value = UiState.Success(emptyList())
            }
        }
    }

    fun setPreferExternalPlayer(preferExternal: Boolean) {
        val updated = _settings.value.copy(preferExternalPlayer = preferExternal)
        localStore.saveSettings(updated)
        _settings.value = updated
        _statusMessage.value = if (preferExternal) {
            "External player set as default for direct streams"
        } else {
            "Built-in Media3 ExoPlayer set as default"
        }
    }

    fun setWatchNowBehavior(behavior: WatchNowBehavior) {
        val updated = _settings.value.copy(watchNowBehavior = behavior.name)
        localStore.saveSettings(updated)
        _settings.value = updated
        _statusMessage.value = "Watch Now mode: ${behavior.label}"
    }

    fun setPreferredSubtitleLang(lang: String) {
        val updated = _settings.value.copy(preferredSubtitleLang = lang)
        localStore.saveSettings(updated)
        _settings.value = updated
    }

    fun updateTorrentServerUrl(url: String) {
        val clean = url.trim()
        val updated = _settings.value.copy(torrentServerUrl = clean)
        localStore.saveSettings(updated)
        _settings.value = updated
        _torrentServerUrl.value = clean
        torrentEngine.configureExternalServerUrl(clean)
        _statusMessage.value = if (clean.isBlank()) {
            "Using built-in BitTorrent streaming engine"
        } else {
            "Configured external torrent server: $clean"
        }
    }

    fun exportBackupJson(): String = localStore.exportBackupJson()

    fun restoreBackupJson(rawJson: String) {
        viewModelScope.launch {
            localStore.restoreBackupJson(rawJson)
                .onSuccess { summary ->
                    refreshLocalLibraryFlows()
                    loadDefaultAndSavedAddons()
                    _statusMessage.value =
                        "Restored ${summary.addonsCount} addons, ${summary.watchlistCount} watchlist, ${summary.favoritesCount} favorites"
                }
                .onFailure { err ->
                    _statusMessage.value = err.message ?: "Invalid CineDrop backup JSON"
                }
        }
    }

    fun clearExternalLaunchRequest() {
        _externalLaunchRequest.value = null
    }

    fun launchExternalPlayer(
        title: String,
        url: String,
        mimeType: String = guessMimeType(url),
        httpHeaders: Map<String, String> = emptyMap()
    ) {
        _externalLaunchRequest.value = ExternalPlayerRequest(
            title = title,
            url = url,
            mimeType = mimeType,
            httpHeaders = httpHeaders
        )
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun submitSearch() {
        refreshRemoteCatalog(_searchQuery.value)
    }

    fun selectCategory(category: MediaCategory?) {
        _selectedCategory.value = category
    }

    fun openDetail(item: MediaItemUi) {
        val enriched = enrichMediaItemWithHints(item)
        saveMediaLookupHint(enriched)
        _selectedDetail.value = enriched
        _selectedEpisodeId.value = null
        _detailMetaState.value = UiState.Success(null)
        _detailAddonResults.value = emptyList()
        _detailSubtitles.value = enriched.subtitles
        resolveDetailForItem(enriched, episodeIdOverride = null)
    }

    fun selectDetailEpisode(video: StremioVideoItem) {
        val item = _selectedDetail.value ?: return
        _selectedEpisodeId.value = video.id
        resolveStreamsForItem(item, episodeIdOverride = video.id, episodeInlineStreams = video.streams)
    }

    private fun enrichMediaItemWithHints(item: MediaItemUi): MediaItemUi {
        if (item.imdbId.isNotBlank()) return item
        val hint = localStore.getMediaHint(item.id)
        if (hint != null) {
            return item.copy(
                imdbId = hint.imdbId,
                stremioType = hint.stremioType,
                stremioAddonUrl = hint.stremioAddonUrl
            )
        }
        val ttMatch = Regex("(tt\\d{5,10})").find(item.id)?.groupValues?.getOrNull(1)
        return if (!ttMatch.isNullOrBlank()) {
            item.copy(
                imdbId = ttMatch,
                stremioType = if (item.category == MediaCategory.SERIES) "series" else "movie"
            )
        } else {
            item
        }
    }

    private fun saveMediaLookupHint(item: MediaItemUi) {
        if (item.imdbId.isBlank()) return
        val hint = StremioMediaHint(
            mediaId = item.id,
            imdbId = item.imdbId,
            stremioType = item.stremioType,
            stremioAddonUrl = item.stremioAddonUrl
        )
        localStore.saveMediaHint(hint)
    }

    private fun resolveDetailForItem(item: MediaItemUi, episodeIdOverride: String?) {
        detailResolutionJob?.cancel()
        detailResolutionJob = viewModelScope.launch {
            val activeAddons = _stremioAddons.value
            val targetId = item.imdbId.ifBlank { item.id }
            val type = item.stremioType.ifBlank {
                if (item.category == MediaCategory.SERIES) "series" else "movie"
            }

            val metaDeferred = async {
                if (activeAddons.any { it.supportsResource("meta", type, targetId) }) {
                    _detailMetaState.value = UiState.Loading
                    stremioService.fetchMeta(activeAddons, item).getOrNull()
                } else {
                    null
                }
            }

            if (!type.equals("series", ignoreCase = true) && item.category != MediaCategory.SERIES) {
                resolveStreamsInCurrentScope(item, episodeIdOverride, emptyList())
                val meta = metaDeferred.await()
                _detailMetaState.value = UiState.Success(meta)
                val effectiveItem = if (meta != null && meta.id.startsWith("tt", true) && !item.imdbId.startsWith("tt", true)) {
                    val updated = item.copy(imdbId = meta.id)
                    saveMediaLookupHint(updated)
                    if (_selectedDetail.value?.id == updated.id) _selectedDetail.value = updated
                    updated
                } else item

                if (meta != null && meta.videos.isNotEmpty() && _selectedEpisodeId.value == null) {
                    val firstVideo = meta.videos.first()
                    _selectedEpisodeId.value = firstVideo.id
                    resolveStreamsInCurrentScope(effectiveItem, firstVideo.id, firstVideo.streams)
                } else if (effectiveItem.imdbId != item.imdbId) {
                    resolveStreamsInCurrentScope(effectiveItem, episodeIdOverride, emptyList())
                }
            } else {
                _detailStreamsState.value = UiState.Loading
                val meta = metaDeferred.await()
                _detailMetaState.value = UiState.Success(meta)
                val effectiveItem = if (meta != null && meta.id.startsWith("tt", true) && !item.imdbId.startsWith("tt", true)) {
                    val updated = item.copy(imdbId = meta.id)
                    saveMediaLookupHint(updated)
                    if (_selectedDetail.value?.id == updated.id) _selectedDetail.value = updated
                    updated
                } else item
                val initialVideo = if (episodeIdOverride != null) {
                    meta?.videos?.firstOrNull { it.id == episodeIdOverride }
                } else {
                    meta?.videos?.firstOrNull { (it.season ?: 1) > 0 } ?: meta?.videos?.firstOrNull()
                }
                val chosenEpisodeId = episodeIdOverride ?: initialVideo?.id
                _selectedEpisodeId.value = chosenEpisodeId
                resolveStreamsInCurrentScope(effectiveItem, chosenEpisodeId, initialVideo?.streams.orEmpty())
            }
        }
    }

    private fun resolveStreamsForItem(
        item: MediaItemUi,
        episodeIdOverride: String? = null,
        episodeInlineStreams: List<StreamOption> = emptyList()
    ) {
        detailResolutionJob?.cancel()
        detailResolutionJob = viewModelScope.launch {
            resolveStreamsInCurrentScope(item, episodeIdOverride, episodeInlineStreams)
        }
    }

    private suspend fun resolveStreamsInCurrentScope(
        item: MediaItemUi,
        episodeIdOverride: String?,
        episodeInlineStreams: List<StreamOption>
    ) {
        val baseOptions = buildBaseStreamOptions(item, episodeInlineStreams)

        val activeAddons = _stremioAddons.value
        val targetId = item.imdbId.ifBlank { item.id }
        val type = item.stremioType.ifBlank {
            if (item.category == MediaCategory.SERIES) "series" else "movie"
        }
        val queryId = stremioService.resolveQueryId(type, targetId, episodeIdOverride)
        val hasStreamAddons = activeAddons.any {
            it.supportsResource("stream", type, targetId) || it.supportsResource("stream", type, queryId)
        }

        if (!hasStreamAddons) {
            _detailAddonResults.value = emptyList()
            _detailStreamsState.value = UiState.Success(baseOptions.distinctBy { it.id })
            if (activeAddons.any { it.supportsResource("subtitles", type, targetId) || it.supportsResource("subtitles", type, queryId) }) {
                _detailSubtitles.value = (item.subtitles + stremioService.fetchSubtitlesForMedia(activeAddons, item, episodeIdOverride))
                    .distinctBy { it.url }
            }
            return
        }

        _detailStreamsState.value = UiState.Loading
        coroutineScope {
            val streamsTask = async {
                runCatching {
                    stremioService.fetchStreamsDetailed(activeAddons, item, episodeIdOverride)
                }.getOrNull()
            }
            val subtitlesTask = async {
                runCatching {
                    stremioService.fetchSubtitlesForMedia(activeAddons, item, episodeIdOverride)
                }.getOrDefault(emptyList())
            }

            val resolution = streamsTask.await()
            val fetchedSubs = subtitlesTask.await()
            _detailSubtitles.value = (item.subtitles + fetchedSubs).distinctBy { it.url }
            _detailAddonResults.value = resolution?.addonResults.orEmpty()
            val combinedStreams = (baseOptions + resolution?.streams.orEmpty()).distinctBy { it.id }
            _detailStreamsState.value = UiState.Success(combinedStreams)
        }
    }

    private fun buildBaseStreamOptions(
        item: MediaItemUi,
        episodeInlineStreams: List<StreamOption> = emptyList()
    ): List<StreamOption> = buildList {
        if (item.streamUrl.isNotBlank() || item.infoHash.isNotBlank()) {
            add(
                StreamOption(
                    id = "${item.id}_primary",
                    title = item.sourceLabel.ifBlank { "Primary Stream" },
                    description = item.subtitle.ifBlank { item.durationLabel },
                    kind = item.streamKind,
                    url = item.streamUrl,
                    infoHash = item.infoHash,
                    fileIdx = item.fileIdx,
                    trackers = item.trackers,
                    addonName = item.sourceLabel.ifBlank { "CineDrop" },
                    requestHeaders = item.requestHeaders,
                    subtitles = item.subtitles
                )
            )
        }
        addAll(item.streams)
        addAll(episodeInlineStreams)
    }

    fun rankStreamsForAutoPlay(options: List<StreamOption>): List<StreamOption> =
        options.sortedBy { opt ->
            when {
                opt.kind == StreamKind.DIRECT_VIDEO && !opt.notWebReady -> 0
                opt.kind == StreamKind.TORRENT -> 1
                opt.kind == StreamKind.HTML_PAGE -> 2
                else -> 3
            }
        }

    fun watchNowAutoPlay(
        item: MediaItemUi,
        startPositionMs: Long = 0L,
        forceExternal: Boolean = false
    ) {
        val enriched = enrichMediaItemWithHints(item)
        saveMediaLookupHint(enriched)
        autoPlayJob?.cancel()
        autoPlayJob = viewModelScope.launch {
            val isActiveDetail = _selectedDetail.value?.id == enriched.id
            if (isActiveDetail) {
                detailResolutionJob?.join()
                val loadedStreams = (_detailStreamsState.value as? UiState.Success)?.data.orEmpty()
                val ranked = rankStreamsForAutoPlay(loadedStreams)
                val best = ranked.firstOrNull()
                if (best != null) {
                    playStreamOption(
                        item = _selectedDetail.value ?: enriched,
                        option = best,
                        forceExternal = forceExternal,
                        startPositionMs = startPositionMs,
                        fallbackStreams = ranked.drop(1)
                    )
                    return@launch
                }
            }

            if (enriched.streamUrl.isNotBlank() || enriched.infoHash.isNotBlank()) {
                val inlineOptions = rankStreamsForAutoPlay(buildBaseStreamOptions(enriched))
                val best = inlineOptions.firstOrNull()
                if (best != null) {
                    playStreamOption(
                        item = enriched,
                        option = best,
                        forceExternal = forceExternal,
                        startPositionMs = startPositionMs,
                        fallbackStreams = inlineOptions.drop(1)
                    )
                    return@launch
                }
            }

            _statusMessage.value = "Finding best stream for '${enriched.title}'…"
            val activeAddons = _stremioAddons.value
            val meta = if (activeAddons.any { it.supportsResource("meta") }) {
                stremioService.fetchMeta(activeAddons, enriched).getOrNull()
            } else null

            val effectiveItem = if (meta != null && meta.id.startsWith("tt", true) && !enriched.imdbId.startsWith("tt", true)) {
                enriched.copy(imdbId = meta.id)
            } else enriched

            val initialVideo = meta?.videos?.firstOrNull { (it.season ?: 1) > 0 } ?: meta?.videos?.firstOrNull()
            val resolution = stremioService.fetchStreamsDetailed(activeAddons, effectiveItem, initialVideo?.id)
            val subs = runCatching {
                stremioService.fetchSubtitlesForMedia(activeAddons, effectiveItem, initialVideo?.id)
            }.getOrDefault(emptyList())

            val candidates = rankStreamsForAutoPlay(
                (buildBaseStreamOptions(effectiveItem, initialVideo?.streams.orEmpty()) + resolution.streams)
                    .distinctBy { it.id }
            )
            val best = candidates.firstOrNull()
            if (best != null) {
                if (subs.isNotEmpty()) {
                    _detailSubtitles.value = (_detailSubtitles.value + subs).distinctBy { it.url }
                }
                if (initialVideo != null && _selectedEpisodeId.value == null) {
                    _selectedEpisodeId.value = initialVideo.id
                }
                playStreamOption(
                    item = effectiveItem,
                    option = best,
                    forceExternal = forceExternal,
                    startPositionMs = startPositionMs,
                    fallbackStreams = candidates.drop(1)
                )
            } else {
                openDetail(effectiveItem)
                _statusMessage.value = "No streams found for '${enriched.title}'. Import a streaming addon in Addons or pick another source."
            }
        }
    }

    fun tryNextPlaybackSource() {
        val current = _playbackRequest.value ?: return
        val nextOption = current.fallbackStreams.firstOrNull() ?: run {
            _statusMessage.value = "No alternate stream sources remaining"
            return
        }
        val baseItem = current.sourceItem ?: MediaItemUi(
            id = current.mediaId,
            title = current.title.substringBefore(" (S"),
            subtitle = current.subtitle,
            description = "",
            category = current.category,
            posterUrl = current.posterUrl,
            imdbId = current.imdbId,
            stremioType = current.stremioType,
            stremioAddonUrl = current.stremioAddonUrl
        )
        torrentEngine.stopSession()
        _statusMessage.value = "Switching to ${nextOption.addonName.ifBlank { "next source" }}: ${nextOption.title}"
        playStreamOption(
            item = baseItem,
            option = nextOption,
            forceExternal = false,
            startPositionMs = current.initialPositionMs,
            fallbackStreams = current.fallbackStreams.drop(1)
        )
    }

    fun closeDetail() {
        detailResolutionJob?.cancel()
        _selectedDetail.value = null
        _detailMetaState.value = UiState.Success(null)
        _selectedEpisodeId.value = null
        _detailAddonResults.value = emptyList()
        _detailSubtitles.value = emptyList()
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun toggleWatchlist(item: MediaItemUi, currentlySaved: Boolean) {
        saveMediaLookupHint(item)
        val current = localStore.loadWatchlist().toMutableList()
        if (currentlySaved) {
            localStore.saveWatchlist(current.filterNot { it.mediaId == item.id })
            _statusMessage.value = "Removed '${item.title}' from Watchlist"
        } else {
            current.removeAll { it.mediaId == item.id }
            current.add(0, item.toLocalMediaRecord())
            localStore.saveWatchlist(current)
            _statusMessage.value = "Added '${item.title}' to Watchlist"
        }
        refreshLocalLibraryFlows()
        if (repository != null) {
            viewModelScope.launch {
                runCatching { repository.toggleWatchlist(item, currentlySaved) }
            }
        }
    }

    fun toggleFavorite(item: MediaItemUi, currentlyFavorite: Boolean) {
        saveMediaLookupHint(item)
        val current = localStore.loadFavorites().toMutableList()
        if (currentlyFavorite) {
            localStore.saveFavorites(current.filterNot { it.mediaId == item.id })
            _statusMessage.value = "Removed '${item.title}' from Favorites"
        } else {
            current.removeAll { it.mediaId == item.id }
            current.add(0, item.toLocalMediaRecord())
            localStore.saveFavorites(current)
            _statusMessage.value = "Added '${item.title}' to Favorites"
        }
        refreshLocalLibraryFlows()
    }

    fun removeWatchProgress(mediaId: String) {
        val remaining = localStore.loadWatchProgress().filterNot { it.mediaId == mediaId }
        localStore.saveWatchProgressList(remaining)
        refreshLocalLibraryFlows()
    }

    fun playMedia(item: MediaItemUi, startPositionMs: Long = 0L, forceExternal: Boolean = false) {
        saveMediaLookupHint(item)
        val kind = when {
            item.streamKind == StreamKind.TORRENT ||
                item.streamUrl.startsWith("magnet:", ignoreCase = true) ||
                item.streamUrl.endsWith(".torrent", ignoreCase = true) -> StreamKind.TORRENT
            item.streamKind == StreamKind.HTML_PAGE ||
                item.category == MediaCategory.HTML_STREAM -> StreamKind.HTML_PAGE
            else -> StreamKind.DIRECT_VIDEO
        }

        when (kind) {
            StreamKind.TORRENT -> {
                val target = item.streamUrl.ifBlank {
                    if (item.infoHash.isNotBlank()) MagnetParser.buildMagnetUri(item.infoHash, item.title, item.trackers) else ""
                }
                if (target.isBlank()) {
                    _statusMessage.value = "No magnet or torrent source available"
                    return
                }
                playTorrentSource(
                    title = item.title,
                    magnetOrUrl = target,
                    posterUrl = item.posterUrl,
                    preferredFileIdx = item.fileIdx,
                    extraTrackers = item.trackers,
                    subtitles = item.subtitles,
                    forceExternal = forceExternal,
                    mediaId = item.id,
                    sourceItem = item
                )
            }
            StreamKind.HTML_PAGE -> {
                if (item.streamUrl.isBlank()) {
                    _statusMessage.value = "No HTML page or embed code provided"
                    return
                }
                if (forceExternal && !item.streamUrl.trimStart().startsWith("<")) {
                    launchExternalPlayer(item.title, item.streamUrl, "text/html", item.requestHeaders)
                    return
                }
                _selectedDetail.value = null
                _playbackRequest.value = PlaybackRequest(
                    mediaId = item.id,
                    title = item.title,
                    subtitle = item.subtitle.ifBlank { "HTML5 Stream" },
                    streamUrl = item.streamUrl,
                    posterUrl = item.posterUrl,
                    category = MediaCategory.HTML_STREAM,
                    streamKind = StreamKind.HTML_PAGE,
                    isLive = false,
                    httpHeaders = item.requestHeaders,
                    subtitles = item.subtitles,
                    imdbId = item.imdbId,
                    stremioType = item.stremioType,
                    stremioAddonUrl = item.stremioAddonUrl,
                    sourceItem = item
                )
            }
            StreamKind.DIRECT_VIDEO -> {
                val targetStream = item.streamUrl
                if (targetStream.isBlank()) {
                    watchNowAutoPlay(item, startPositionMs, forceExternal)
                    return
                }
                if (forceExternal || _settings.value.preferExternalPlayer) {
                    launchExternalPlayer(item.title, targetStream, guessMimeType(targetStream), item.requestHeaders)
                    return
                }
                _selectedDetail.value = null
                _playbackRequest.value = PlaybackRequest(
                    mediaId = item.id,
                    title = item.title,
                    subtitle = item.subtitle,
                    streamUrl = targetStream,
                    posterUrl = item.posterUrl,
                    category = item.category,
                    streamKind = StreamKind.DIRECT_VIDEO,
                    isLive = item.isLive,
                    initialPositionMs = startPositionMs,
                    httpHeaders = item.requestHeaders,
                    subtitles = item.subtitles,
                    imdbId = item.imdbId,
                    stremioType = item.stremioType,
                    stremioAddonUrl = item.stremioAddonUrl,
                    sourceItem = item
                )
            }
        }
    }

    fun playStreamOption(
        item: MediaItemUi,
        option: StreamOption,
        forceExternal: Boolean = false,
        startPositionMs: Long = 0L,
        fallbackStreams: List<StreamOption>? = null
    ) {
        saveMediaLookupHint(item)
        val mergedSubtitles = (option.subtitles + _detailSubtitles.value).distinctBy { it.url }
        val activeEpId = _selectedEpisodeId.value.orEmpty()
        val episodeTag = activeEpId
            .takeIf { it.isNotBlank() && it != item.imdbId }
            ?.let { id ->
                val parts = id.split(":")
                if (parts.size >= 3) "S${parts[parts.size - 2]}E${parts.last()}" else null
            }
        val playTitle = if (episodeTag != null) "${item.title} ($episodeTag)" else item.title
        val metaVideos = (_detailMetaState.value as? UiState.Success)?.data?.videos.orEmpty()
        val currentIdx = if (activeEpId.isNotBlank()) metaVideos.indexOfFirst { it.id == activeEpId } else -1
        val nextEp = if (currentIdx >= 0 && currentIdx + 1 < metaVideos.size) metaVideos[currentIdx + 1] else null

        val computedFallbacks = fallbackStreams ?: run {
            val loaded = (_detailStreamsState.value as? UiState.Success)?.data.orEmpty()
            rankStreamsForAutoPlay(loaded.filter { it.id != option.id })
        }

        when (option.kind) {
            StreamKind.TORRENT -> {
                val target = option.url.ifBlank {
                    MagnetParser.buildMagnetUri(option.infoHash, option.filename.ifBlank { playTitle }, option.trackers)
                }
                playTorrentSource(
                    title = playTitle,
                    magnetOrUrl = target,
                    posterUrl = item.posterUrl,
                    preferredFileIdx = option.fileIdx,
                    extraTrackers = option.trackers,
                    subtitles = mergedSubtitles,
                    forceExternal = forceExternal || _settings.value.preferExternalPlayer,
                    mediaId = item.id,
                    episodeId = activeEpId,
                    nextEpisode = nextEp,
                    sourceItem = item,
                    fallbackStreams = computedFallbacks
                )
            }
            StreamKind.HTML_PAGE -> {
                if (forceExternal) {
                    launchExternalPlayer(playTitle, option.url, "text/html", option.requestHeaders)
                    return
                }
                _selectedDetail.value = null
                _playbackRequest.value = PlaybackRequest(
                    mediaId = item.id,
                    title = playTitle,
                    subtitle = listOf(option.addonName, option.title).filter { it.isNotBlank() }.joinToString(" • ").ifBlank { "HTML Stream" },
                    streamUrl = option.url,
                    posterUrl = item.posterUrl,
                    category = MediaCategory.HTML_STREAM,
                    streamKind = StreamKind.HTML_PAGE,
                    initialPositionMs = startPositionMs,
                    httpHeaders = option.requestHeaders,
                    subtitles = mergedSubtitles,
                    imdbId = item.imdbId,
                    stremioType = item.stremioType,
                    stremioAddonUrl = item.stremioAddonUrl,
                    episodeId = activeEpId,
                    nextEpisode = nextEp,
                    sourceItem = item,
                    fallbackStreams = computedFallbacks
                )
            }
            StreamKind.DIRECT_VIDEO -> {
                if (forceExternal || _settings.value.preferExternalPlayer) {
                    launchExternalPlayer(
                        title = playTitle,
                        url = option.url,
                        mimeType = guessMimeType(option.url, option.filename),
                        httpHeaders = option.requestHeaders
                    )
                    return
                }
                _selectedDetail.value = null
                _playbackRequest.value = PlaybackRequest(
                    mediaId = item.id,
                    title = playTitle,
                    subtitle = listOf(option.addonName, option.title).filter { it.isNotBlank() }.joinToString(" • "),
                    streamUrl = option.url,
                    posterUrl = item.posterUrl,
                    category = item.category,
                    streamKind = StreamKind.DIRECT_VIDEO,
                    isLive = item.isLive,
                    initialPositionMs = startPositionMs,
                    httpHeaders = option.requestHeaders,
                    subtitles = mergedSubtitles,
                    imdbId = item.imdbId,
                    stremioType = item.stremioType,
                    stremioAddonUrl = item.stremioAddonUrl,
                    episodeId = activeEpId,
                    nextEpisode = nextEp,
                    sourceItem = item,
                    fallbackStreams = computedFallbacks
                )
            }
        }
    }

    fun playNextEpisode() {
        val current = _playbackRequest.value ?: return
        val nextEp = current.nextEpisode ?: return
        val baseItem = current.sourceItem ?: MediaItemUi(
            id = current.mediaId,
            title = current.title.substringBefore(" (S"),
            subtitle = current.subtitle,
            description = "",
            category = current.category,
            posterUrl = current.posterUrl,
            imdbId = current.imdbId,
            stremioType = current.stremioType,
            stremioAddonUrl = current.stremioAddonUrl
        )
        closePlayer()
        openDetail(baseItem)
        selectDetailEpisode(nextEp)
    }

    fun playTorrentSource(
        title: String,
        magnetOrUrl: String,
        posterUrl: String = "",
        torrentBytes: ByteArray? = null,
        preferredFileIdx: Int? = null,
        extraTrackers: List<String> = emptyList(),
        subtitles: List<StremioSubtitleTrack> = emptyList(),
        forceExternal: Boolean = false,
        mediaId: String = "",
        episodeId: String = "",
        nextEpisode: StremioVideoItem? = null,
        sourceItem: MediaItemUi? = null,
        fallbackStreams: List<StreamOption> = emptyList()
    ) {
        viewModelScope.launch {
            if (!forceExternal) {
                _selectedDetail.value = null
            }
            _statusMessage.value = "Starting torrent stream for ${title.ifBlank { "Torrent" }}…"
            torrentEngine.startSession(
                title = title,
                sourceUrlOrMagnet = magnetOrUrl,
                torrentFileBytes = torrentBytes,
                preferredFileIdx = preferredFileIdx,
                extraTrackers = extraTrackers
            ).onSuccess { localStreamUrl ->
                if (forceExternal) {
                    launchExternalPlayer(title.ifBlank { "Torrent Stream" }, localStreamUrl, "video/*")
                } else {
                    _playbackRequest.value = PlaybackRequest(
                        mediaId = mediaId.ifBlank { "torrent_${magnetOrUrl.hashCode().toUInt()}" },
                        title = title.ifBlank { "Torrent Stream" },
                        subtitle = "BitTorrent Streaming",
                        streamUrl = localStreamUrl,
                        posterUrl = posterUrl,
                        category = sourceItem?.category ?: MediaCategory.TORRENT,
                        streamKind = StreamKind.TORRENT,
                        isLive = false,
                        subtitles = subtitles,
                        imdbId = sourceItem?.imdbId.orEmpty(),
                        stremioType = sourceItem?.stremioType ?: "movie",
                        stremioAddonUrl = sourceItem?.stremioAddonUrl.orEmpty(),
                        episodeId = episodeId,
                        nextEpisode = nextEpisode,
                        sourceItem = sourceItem,
                        fallbackStreams = fallbackStreams
                    )
                }
            }.onFailure { err ->
                _statusMessage.value = err.message ?: "Unable to start torrent stream"
            }
        }
    }

    fun playHtmlStream(title: String, htmlOrUrl: String, httpHeaders: Map<String, String> = emptyMap()) {
        val clean = htmlOrUrl.trim()
        if (clean.isBlank()) {
            _statusMessage.value = "Enter a valid HTML page URL or embed snippet"
            return
        }
        _selectedDetail.value = null
        _playbackRequest.value = PlaybackRequest(
            mediaId = "html_${clean.hashCode().toUInt()}",
            title = title.ifBlank { "HTML5 Web Stream" },
            subtitle = "WebView HTML5 Player",
            streamUrl = clean,
            posterUrl = "",
            category = MediaCategory.HTML_STREAM,
            streamKind = StreamKind.HTML_PAGE,
            httpHeaders = httpHeaders
        )
    }

    fun switchHtmlToNativeMedia3(title: String, extractedVideoUrl: String) {
        val current = _playbackRequest.value
        _playbackRequest.value = PlaybackRequest(
            mediaId = current?.mediaId ?: "extracted_${extractedVideoUrl.hashCode().toUInt()}",
            title = title.ifBlank { "Extracted HTML Stream" },
            subtitle = "Extracted from HTML5 • Media3",
            streamUrl = extractedVideoUrl,
            posterUrl = current?.posterUrl.orEmpty(),
            category = MediaCategory.HTML_STREAM,
            streamKind = StreamKind.DIRECT_VIDEO,
            httpHeaders = current?.httpHeaders.orEmpty(),
            subtitles = current?.subtitles.orEmpty(),
            imdbId = current?.imdbId.orEmpty(),
            stremioType = current?.stremioType ?: "movie",
            stremioAddonUrl = current?.stremioAddonUrl.orEmpty(),
            episodeId = current?.episodeId.orEmpty(),
            nextEpisode = current?.nextEpisode,
            sourceItem = current?.sourceItem
        )
    }

    fun playChannel(channel: M3uChannel, forceExternal: Boolean = false) {
        if (forceExternal || _settings.value.preferExternalPlayer) {
            launchExternalPlayer(channel.name, channel.streamUrl, guessMimeType(channel.streamUrl))
            return
        }
        torrentEngine.stopSession()
        _playbackRequest.value = PlaybackRequest(
            mediaId = channel.id,
            title = channel.name,
            subtitle = "${channel.group} • ${channel.sourceName}",
            streamUrl = channel.streamUrl,
            posterUrl = channel.logoUrl,
            category = MediaCategory.LIVE_TV,
            streamKind = StreamKind.DIRECT_VIDEO,
            isLive = true
        )
    }

    fun playDirectUrl(title: String, url: String, isLive: Boolean = false, forceExternal: Boolean = false) {
        val cleanUrl = url.trim()
        if (cleanUrl.isBlank()) {
            _statusMessage.value = "Enter a valid stream URL"
            return
        }
        when {
            cleanUrl.startsWith("magnet:?", ignoreCase = true) || cleanUrl.endsWith(".torrent", ignoreCase = true) -> {
                playTorrentSource(title.ifBlank { "Torrent Stream" }, cleanUrl, forceExternal = forceExternal)
            }
            cleanUrl.startsWith("<") -> {
                playHtmlStream(title.ifBlank { "HTML5 Embed" }, cleanUrl)
            }
            forceExternal || _settings.value.preferExternalPlayer -> {
                launchExternalPlayer(title.ifBlank { "Custom Stream" }, cleanUrl, guessMimeType(cleanUrl))
            }
            else -> {
                torrentEngine.stopSession()
                _playbackRequest.value = PlaybackRequest(
                    mediaId = "custom_${cleanUrl.hashCode().toUInt()}",
                    title = title.ifBlank { "Custom Stream" },
                    subtitle = "Direct Stream",
                    streamUrl = cleanUrl,
                    posterUrl = "",
                    category = MediaCategory.CUSTOM,
                    streamKind = StreamKind.DIRECT_VIDEO,
                    isLive = isLive
                )
            }
        }
    }

    fun closePlayer() {
        torrentEngine.stopSession()
        _playbackRequest.value = null
    }

    fun savePlaybackProgress(positionMs: Long, durationMs: Long) {
        val req = _playbackRequest.value ?: return
        if (req.isLive || req.streamKind == StreamKind.HTML_PAGE || req.mediaId.isBlank() || durationMs <= 0L) return
        val existing = localStore.loadWatchProgress().toMutableList()
        existing.removeAll { it.mediaId == req.mediaId }
        existing.add(
            0,
            LocalWatchProgressRecord(
                mediaId = req.mediaId,
                title = req.title,
                category = req.category.name,
                posterUrl = req.posterUrl,
                streamUrl = req.streamUrl,
                subtitle = req.subtitle,
                positionMs = positionMs.coerceIn(0L, durationMs),
                durationMs = durationMs,
                imdbId = req.imdbId,
                stremioType = req.stremioType,
                stremioAddonUrl = req.stremioAddonUrl,
                episodeId = req.episodeId,
                updatedAtMs = System.currentTimeMillis()
            )
        )
        localStore.saveWatchProgressList(existing.take(60))
        refreshLocalLibraryFlows()

        if (repository != null) {
            viewModelScope.launch {
                runCatching {
                    repository.saveWatchProgress(
                        mediaId = req.mediaId,
                        title = req.title,
                        category = req.category,
                        posterUrl = req.posterUrl,
                        streamUrl = req.streamUrl,
                        positionMs = positionMs,
                        durationMs = durationMs
                    )
                }
            }
        }
    }

    fun importM3uFromUrl(name: String, url: String) {
        val cleanName = name.trim().ifBlank { "Custom M3U" }
        val cleanUrl = url.trim()
        if (cleanUrl.isBlank()) {
            _statusMessage.value = "Please enter an M3U playlist URL"
            return
        }
        viewModelScope.launch {
            _isImportingM3u.value = true
            m3uParser.fetchAndParse(cleanUrl, cleanName)
                .onSuccess { parsedChannels ->
                    val existingUrls = _liveChannels.value.map { it.streamUrl }.toSet()
                    val fresh = parsedChannels.filter { it.streamUrl !in existingUrls }
                    _liveChannels.value = fresh + _liveChannels.value
                    saveLocalSourceRecord(cleanName, SourceType.M3U_URL, cleanUrl, parsedChannels.size)
                    if (repository != null) {
                        runCatching { repository.addSource(cleanName, SourceType.M3U_URL, cleanUrl, parsedChannels.size) }
                    }
                    _statusMessage.value = "Imported ${parsedChannels.size} channels from $cleanName"
                }
                .onFailure { err ->
                    _statusMessage.value = err.message ?: "Failed to import M3U playlist"
                }
            _isImportingM3u.value = false
        }
    }

    fun importM3uFromContent(name: String, rawText: String) {
        val parsed = m3uParser.parseContent(rawText, name.ifBlank { "Local M3U" })
        if (parsed.isEmpty()) {
            _statusMessage.value = "No HTTP/HTTPS streams found in selected playlist"
            return
        }
        val existingUrls = _liveChannels.value.map { it.streamUrl }.toSet()
        val fresh = parsed.filter { it.streamUrl !in existingUrls }
        _liveChannels.value = fresh + _liveChannels.value
        saveLocalSourceRecord(name.ifBlank { "Local M3U" }, SourceType.M3U_URL, "local://m3u", parsed.size)
        if (repository != null) {
            viewModelScope.launch {
                runCatching { repository.addSource(name.ifBlank { "Local M3U" }, SourceType.M3U_URL, "local://m3u", parsed.size) }
            }
        }
        _statusMessage.value = "Loaded ${parsed.size} channels from file"
    }

    fun addCustomSource(name: String, type: SourceType, url: String) {
        if (type == SourceType.STREMIO_ADDON) {
            importStremioAddons(url)
            return
        }
        val cleanName = name.trim().ifBlank { type.label }
        val cleanUrl = url.trim()
        if (cleanUrl.isBlank()) {
            _statusMessage.value = "Source URL cannot be empty"
            return
        }
        saveLocalSourceRecord(cleanName, type, cleanUrl, 1)
        if (type == SourceType.DIRECT_STREAM) {
            val channel = M3uChannel(
                id = "src_${cleanUrl.hashCode().toUInt()}",
                name = cleanName,
                streamUrl = cleanUrl,
                group = "Custom",
                sourceName = "My Sources"
            )
            _liveChannels.value = listOf(channel) + _liveChannels.value
        }
        _statusMessage.value = "Saved source '$cleanName'"
        if (repository != null) {
            viewModelScope.launch {
                runCatching { repository.addSource(cleanName, type, cleanUrl, 1) }
            }
        }
    }

    fun deleteSource(sourceId: String, sourceUrl: String = "", sourceType: String = "") {
        localStore.saveSources(localStore.loadSources().filterNot { it.id == sourceId })
        if (sourceType == SourceType.STREMIO_ADDON.name) {
            val normalized = if (sourceUrl.isNotBlank()) stremioService.normalizeAddonUrls(sourceUrl).second else ""
            _installedAddons.value = _installedAddons.value.filterNot {
                it.sourceId == sourceId || (normalized.isNotBlank() && it.manifestUrl == normalized)
            }
            if (normalized.isNotBlank()) knownRemoteSourceUrls.remove(normalized)
            persistInstalledAddons()
            syncManifestListFromInstalled()
            refreshRemoteCatalog()
        }
        refreshLocalLibraryFlows()
        if (repository != null) {
            viewModelScope.launch {
                runCatching { repository.deleteSource(sourceId) }
            }
        }
    }

    private fun saveLocalSourceRecord(name: String, type: SourceType, url: String, count: Int) {
        val current = localStore.loadSources().toMutableList()
        val id = "src_${type.name}_${url.hashCode().toUInt()}"
        current.removeAll { it.id == id }
        current.add(
            0,
            LocalSourceRecord(
                id = id,
                name = name,
                sourceType = type.name,
                url = url,
                channelCount = count.toLong(),
                createdAtMs = System.currentTimeMillis()
            )
        )
        localStore.saveSources(current)
        refreshLocalLibraryFlows()
    }

    private fun MediaItemUi.toLocalMediaRecord(): LocalMediaRecord = LocalMediaRecord(
        mediaId = id,
        title = title,
        category = category.name,
        posterUrl = posterUrl,
        bannerUrl = bannerUrl,
        streamUrl = streamUrl,
        subtitle = subtitle,
        imdbId = imdbId,
        stremioType = stremioType,
        stremioAddonUrl = stremioAddonUrl,
        streamKind = streamKind.name,
        updatedAtMs = System.currentTimeMillis()
    )

    private fun guessMimeType(url: String, filename: String = ""): String {
        val target = (filename.ifBlank { url }).substringBefore("?").lowercase()
        return when {
            target.endsWith(".m3u8") -> "application/x-mpegURL"
            target.endsWith(".mpd") -> "application/dash+xml"
            target.endsWith(".mkv") -> "video/x-matroska"
            target.endsWith(".webm") -> "video/webm"
            target.endsWith(".mp4") || target.endsWith(".m4v") -> "video/mp4"
            else -> "video/*"
        }
    }

    fun createWatchParty(mediaTitle: String, streamUrl: String, posterUrl: String = "") {
        val repo = repository ?: run {
            _statusMessage.value = "Watch Party requires optional Firebase Cloud configuration"
            return
        }
        viewModelScope.launch {
            repo.createWatchParty(mediaTitle, streamUrl, posterUrl)
                .onSuccess { party ->
                    _activePartyId.value = party.roomCode
                    _statusMessage.value = "Party ${party.roomCode} created!"
                }
                .onFailure { err ->
                    _statusMessage.value = err.message ?: "Could not create Watch Party"
                }
        }
    }

    fun joinWatchParty(roomCode: String) {
        val repo = repository ?: run {
            _statusMessage.value = "Watch Party requires optional Firebase Cloud configuration"
            return
        }
        viewModelScope.launch {
            repo.joinWatchParty(roomCode)
                .onSuccess { party ->
                    _activePartyId.value = party.roomCode
                    _statusMessage.value = "Joined party ${party.roomCode}"
                }
                .onFailure { err ->
                    _statusMessage.value = err.message ?: "Could not join room"
                }
        }
    }

    fun openExistingParty(partyId: String) {
        _activePartyId.value = partyId
    }

    fun closeActivePartyView() {
        _activePartyId.value = null
    }

    fun syncPartyPlayback(partyId: String, playbackState: PlaybackState, positionMs: Long) {
        val repo = repository ?: return
        viewModelScope.launch {
            repo.syncPartyPlayback(partyId, playbackState, positionMs)
                .onFailure { err -> _statusMessage.value = err.message ?: "Sync failed" }
        }
    }

    fun endOrLeaveParty(party: WatchParty) {
        val repo = repository ?: return
        viewModelScope.launch {
            repo.endOrLeaveParty(party)
                .onSuccess {
                    _activePartyId.value = null
                    _statusMessage.value = if (party.hostUid == currentUserId) "Watch Party ended" else "Left Watch Party"
                }
                .onFailure { err ->
                    _statusMessage.value = err.message ?: "Could not leave party"
                }
        }
    }

    fun sendPartyMessage(party: WatchParty, text: String) {
        val repo = repository ?: return
        viewModelScope.launch {
            repo.sendPartyMessage(party, text)
                .onFailure { err -> _statusMessage.value = err.message ?: "Message failed to send" }
        }
    }
}
