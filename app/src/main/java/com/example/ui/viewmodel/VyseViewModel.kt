package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.VyseRepository
import com.example.data.model.M3uChannel
import com.example.data.model.MediaCategory
import com.example.data.model.MediaItemUi
import com.example.data.model.MediaSourceConfig
import com.example.data.model.PartyMessage
import com.example.data.model.PlaybackState
import com.example.data.model.SourceType
import com.example.data.model.StreamKind
import com.example.data.model.StreamOption
import com.example.data.model.UiState
import com.example.data.model.WatchParty
import com.example.data.model.WatchProgress
import com.example.data.model.WatchlistItem
import com.example.data.remote.CuratedCatalog
import com.example.data.remote.M3uParser
import com.example.data.remote.MagnetParser
import com.example.data.remote.StremioManifest
import com.example.data.remote.StremioService
import com.example.data.remote.TorrentSessionStatus
import com.example.data.remote.TorrentStreamEngine
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
    val partyId: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class VyseViewModel(
    private val repository: VyseRepository,
    val currentUserId: String,
    private val stremioService: StremioService = StremioService(),
    private val torrentEngine: TorrentStreamEngine = TorrentStreamEngine(),
    private val m3uParser: M3uParser = M3uParser()
) : ViewModel() {

    private companion object {
        const val TAG = "VyseVM"
        const val STOP_TIMEOUT_MS = 5000L
        const val DEFAULT_CINEMETA_URL = "https://v3-cinemeta.strem.io/manifest.json"
    }

    val openCinema: List<MediaItemUi> = CuratedCatalog.openCinemaFilms
    val openTorrents: List<MediaItemUi> = CuratedCatalog.openTorrentStreams
    val openHtmlStreams: List<MediaItemUi> = CuratedCatalog.openHtmlStreams

    private val _stremioAddons = MutableStateFlow<List<StremioManifest>>(emptyList())
    val stremioAddons: StateFlow<List<StremioManifest>> = _stremioAddons.asStateFlow()

    private val _stremioCatalogState = MutableStateFlow<UiState<List<MediaItemUi>>>(UiState.Loading)
    val stremioCatalogState: StateFlow<UiState<List<MediaItemUi>>> = _stremioCatalogState.asStateFlow()

    private val _detailStreamsState = MutableStateFlow<UiState<List<StreamOption>>>(UiState.Success(emptyList()))
    val detailStreamsState: StateFlow<UiState<List<StreamOption>>> = _detailStreamsState.asStateFlow()

    val torrentStatus: StateFlow<TorrentSessionStatus> = torrentEngine.status

    private val _torrentServerUrl = MutableStateFlow("")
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

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _isImportingM3u = MutableStateFlow(false)
    val isImportingM3u: StateFlow<Boolean> = _isImportingM3u.asStateFlow()

    private val _isInstallingAddon = MutableStateFlow(false)
    val isInstallingAddon: StateFlow<Boolean> = _isInstallingAddon.asStateFlow()

    private val _activePartyId = MutableStateFlow<String?>(null)
    val activePartyId: StateFlow<String?> = _activePartyId.asStateFlow()

    val watchlistState: StateFlow<UiState<List<WatchlistItem>>> =
        repository.observeWatchlist(currentUserId)
            .toUiStateFlow("Failed to load watchlist")

    val watchProgressState: StateFlow<UiState<List<WatchProgress>>> =
        repository.observeWatchProgress(currentUserId)
            .toUiStateFlow("Failed to load watch progress")

    val sourcesState: StateFlow<UiState<List<MediaSourceConfig>>> =
        repository.observeSources(currentUserId)
            .toUiStateFlow("Failed to load sources")

    val myPartiesState: StateFlow<UiState<List<WatchParty>>> =
        repository.observeMyWatchParties(currentUserId)
            .toUiStateFlow("Failed to load watch parties")

    val activePartyState: StateFlow<UiState<WatchParty?>> =
        _activePartyId.flatMapLatest { id ->
            if (id.isNullOrBlank()) flowOf(UiState.Success(null))
            else repository.observeParty(id).map<WatchParty?, UiState<WatchParty?>> { UiState.Success(it) }
                .catch { error ->
                    val firestoreError = unwrapFirestoreError(error)
                    if (firestoreError == null && error is CancellationException) throw error
                    emit(UiState.Error((firestoreError ?: error).message ?: "Party sync error"))
                }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Success(null))

    val activePartyMessagesState: StateFlow<UiState<List<PartyMessage>>> =
        _activePartyId.flatMapLatest { id ->
            if (id.isNullOrBlank()) flowOf(UiState.Success(emptyList()))
            else repository.observePartyMessages(id, currentUserId).toUiStateFlow("Chat sync error")
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Success(emptyList()))

    private val syncedAddonUrls = mutableSetOf<String>()

    init {
        viewModelScope.launch {
            repository.ensureUserProfile()
        }
        viewModelScope.launch {
            loadDefaultAndSavedAddons()
        }
        viewModelScope.launch {
            sourcesState.collect { state ->
                if (state is UiState.Success) {
                    val addonUrls = state.data
                        .filter { it.sourceType == SourceType.STREMIO_ADDON.name }
                        .map { it.url }
                    val newUrls = addonUrls.filter { it !in syncedAddonUrls }
                    if (newUrls.isNotEmpty()) {
                        syncedAddonUrls.addAll(newUrls)
                        newUrls.forEach { url ->
                            stremioService.fetchManifest(url).onSuccess { manifest ->
                                addManifestIfAbsent(manifest)
                            }
                        }
                        refreshRemoteCatalog()
                    }
                }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        torrentEngine.stopSession()
    }

    private suspend fun loadDefaultAndSavedAddons() {
        _stremioCatalogState.value = UiState.Loading
        syncedAddonUrls.add(DEFAULT_CINEMETA_URL)
        stremioService.fetchManifest(DEFAULT_CINEMETA_URL)
            .onSuccess { manifest ->
                addManifestIfAbsent(manifest)
                refreshRemoteCatalog()
            }
            .onFailure { err ->
                _stremioCatalogState.value = UiState.Error(err.message ?: "Unable to load Stremio catalog")
            }
    }

    private fun addManifestIfAbsent(manifest: StremioManifest) {
        val existing = _stremioAddons.value
        if (existing.none { it.manifestUrl == manifest.manifestUrl || it.id == manifest.id }) {
            _stremioAddons.value = existing + manifest
        }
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
        viewModelScope.launch {
            val addons = _stremioAddons.value
            if (addons.isEmpty()) {
                loadDefaultAndSavedAddons()
                return@launch
            }
            _stremioCatalogState.value = UiState.Loading
            val aggregated = mutableListOf<MediaItemUi>()
            var lastError: String? = null

            for (addon in addons) {
                val catalogsToQuery = addon.catalogs.take(2)
                for (catalog in catalogsToQuery) {
                    if (query.isNotBlank() && !catalog.supportsSearch) continue
                    stremioService.fetchCatalog(addon, catalog, query)
                        .onSuccess { items -> aggregated.addAll(items) }
                        .onFailure { err -> lastError = err.message }
                }
            }

            if (aggregated.isEmpty() && query.isNotBlank()) {
                // Fallback local filter if addon catalog doesn't declare search extra
                for (addon in addons) {
                    val firstCat = addon.catalogs.firstOrNull() ?: continue
                    stremioService.fetchCatalog(addon, firstCat, "")
                        .onSuccess { items ->
                            aggregated.addAll(
                                items.filter {
                                    it.title.contains(query, ignoreCase = true) ||
                                        it.genres.any { g -> g.contains(query, ignoreCase = true) }
                                }
                            )
                        }
                }
            }

            if (aggregated.isNotEmpty()) {
                _stremioCatalogState.value = UiState.Success(aggregated.distinctBy { it.id }.take(40))
            } else if (lastError != null) {
                _stremioCatalogState.value = UiState.Error(lastError!!)
            } else {
                _stremioCatalogState.value = UiState.Success(emptyList())
            }
        }
    }

    fun installStremioAddon(rawUrl: String) {
        val cleanUrl = rawUrl.trim()
        if (cleanUrl.isBlank()) {
            _statusMessage.value = "Enter a Stremio addon manifest URL"
            return
        }
        viewModelScope.launch {
            _isInstallingAddon.value = true
            stremioService.fetchManifest(cleanUrl)
                .onSuccess { manifest ->
                    addManifestIfAbsent(manifest)
                    syncedAddonUrls.add(manifest.manifestUrl)
                    repository.addSource(
                        name = manifest.name,
                        sourceType = SourceType.STREMIO_ADDON,
                        url = manifest.manifestUrl,
                        channelCount = manifest.catalogs.size
                    )
                    _statusMessage.value = "Installed Stremio addon '${manifest.name}'"
                    refreshRemoteCatalog()
                }
                .onFailure { err ->
                    _statusMessage.value = err.message ?: "Could not load Stremio manifest.json"
                }
            _isInstallingAddon.value = false
        }
    }

    fun updateTorrentServerUrl(url: String) {
        val clean = url.trim()
        _torrentServerUrl.value = clean
        torrentEngine.configureExternalServerUrl(clean)
        _statusMessage.value = if (clean.isBlank()) {
            "Using built-in BitTorrent streaming engine"
        } else {
            "Configured external torrent server: $clean"
        }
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
        _selectedDetail.value = item
        resolveStreamsForItem(item)
    }

    private fun resolveStreamsForItem(item: MediaItemUi) {
        viewModelScope.launch {
            val baseOptions = buildList {
                if (item.streamUrl.isNotBlank()) {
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
                            addonName = item.sourceLabel.ifBlank { "VyseTV" }
                        )
                    )
                }
                addAll(item.streams)
            }

            if (item.imdbId.isBlank() && _stremioAddons.value.none { it.supportsResource("stream") }) {
                _detailStreamsState.value = UiState.Success(baseOptions)
                return@launch
            }

            _detailStreamsState.value = UiState.Loading
            val addonStreams = runCatching {
                stremioService.fetchStreamsForMedia(_stremioAddons.value, item)
            }.getOrDefault(emptyList())
            _detailStreamsState.value = UiState.Success((baseOptions + addonStreams).distinctBy { it.id })
        }
    }

    fun closeDetail() {
        _selectedDetail.value = null
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun toggleWatchlist(item: MediaItemUi, currentlySaved: Boolean) {
        viewModelScope.launch {
            repository.toggleWatchlist(item, currentlySaved)
                .onSuccess { saved ->
                    _statusMessage.value = if (saved) "Added '${item.title}' to Watchlist" else "Removed from Watchlist"
                }
                .onFailure { err ->
                    _statusMessage.value = err.message ?: "Could not update Watchlist"
                }
        }
    }

    fun playMedia(item: MediaItemUi, startPositionMs: Long = 0L) {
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
                    extraTrackers = item.trackers
                )
            }
            StreamKind.HTML_PAGE -> {
                if (item.streamUrl.isBlank()) {
                    _statusMessage.value = "No HTML page or embed code provided"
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
                    isLive = false
                )
            }
            StreamKind.DIRECT_VIDEO -> {
                val targetStream = item.streamUrl
                if (targetStream.isBlank()) {
                    _statusMessage.value = "Select a Stremio stream or install a Stremio stream addon in Library"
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
                    initialPositionMs = startPositionMs
                )
            }
        }
    }

    fun playStreamOption(item: MediaItemUi, option: StreamOption) {
        when (option.kind) {
            StreamKind.TORRENT -> {
                val target = option.url.ifBlank {
                    MagnetParser.buildMagnetUri(option.infoHash, item.title, option.trackers)
                }
                playTorrentSource(
                    title = item.title,
                    magnetOrUrl = target,
                    posterUrl = item.posterUrl,
                    preferredFileIdx = option.fileIdx,
                    extraTrackers = option.trackers
                )
            }
            StreamKind.HTML_PAGE -> {
                _selectedDetail.value = null
                _playbackRequest.value = PlaybackRequest(
                    mediaId = item.id,
                    title = item.title,
                    subtitle = option.addonName.ifBlank { "HTML Stream" },
                    streamUrl = option.url,
                    posterUrl = item.posterUrl,
                    category = MediaCategory.HTML_STREAM,
                    streamKind = StreamKind.HTML_PAGE
                )
            }
            StreamKind.DIRECT_VIDEO -> {
                _selectedDetail.value = null
                _playbackRequest.value = PlaybackRequest(
                    mediaId = item.id,
                    title = item.title,
                    subtitle = "${option.addonName} • ${option.title}",
                    streamUrl = option.url,
                    posterUrl = item.posterUrl,
                    category = item.category,
                    streamKind = StreamKind.DIRECT_VIDEO
                )
            }
        }
    }

    fun playTorrentSource(
        title: String,
        magnetOrUrl: String,
        posterUrl: String = "",
        torrentBytes: ByteArray? = null,
        preferredFileIdx: Int? = null,
        extraTrackers: List<String> = emptyList()
    ) {
        viewModelScope.launch {
            _selectedDetail.value = null
            _statusMessage.value = "Starting torrent stream for ${title.ifBlank { "Torrent" }}…"
            torrentEngine.startSession(
                title = title,
                sourceUrlOrMagnet = magnetOrUrl,
                torrentFileBytes = torrentBytes,
                preferredFileIdx = preferredFileIdx,
                extraTrackers = extraTrackers
            ).onSuccess { localStreamUrl ->
                _playbackRequest.value = PlaybackRequest(
                    mediaId = "torrent_${magnetOrUrl.hashCode().toUInt()}",
                    title = title.ifBlank { "Torrent Stream" },
                    subtitle = "BitTorrent Streaming",
                    streamUrl = localStreamUrl,
                    posterUrl = posterUrl,
                    category = MediaCategory.TORRENT,
                    streamKind = StreamKind.TORRENT,
                    isLive = false
                )
            }.onFailure { err ->
                _statusMessage.value = err.message ?: "Unable to start torrent stream"
            }
        }
    }

    fun playHtmlStream(title: String, htmlOrUrl: String) {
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
            streamKind = StreamKind.HTML_PAGE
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
            streamKind = StreamKind.DIRECT_VIDEO
        )
    }

    fun playChannel(channel: M3uChannel) {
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

    fun playDirectUrl(title: String, url: String, isLive: Boolean = false) {
        val cleanUrl = url.trim()
        if (cleanUrl.isBlank()) {
            _statusMessage.value = "Enter a valid stream URL"
            return
        }
        when {
            cleanUrl.startsWith("magnet:?", ignoreCase = true) || cleanUrl.endsWith(".torrent", ignoreCase = true) -> {
                playTorrentSource(title.ifBlank { "Torrent Stream" }, cleanUrl)
            }
            cleanUrl.startsWith("<") -> {
                playHtmlStream(title.ifBlank { "HTML5 Embed" }, cleanUrl)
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
        viewModelScope.launch {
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
                    repository.addSource(cleanName, SourceType.M3U_URL, cleanUrl, parsedChannels.size)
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
        viewModelScope.launch {
            repository.addSource(name.ifBlank { "Local M3U" }, SourceType.M3U_URL, "local://m3u", parsed.size)
        }
        _statusMessage.value = "Loaded ${parsed.size} channels from file"
    }

    fun addCustomSource(name: String, type: SourceType, url: String) {
        if (type == SourceType.STREMIO_ADDON) {
            installStremioAddon(url)
            return
        }
        viewModelScope.launch {
            repository.addSource(name, type, url, 1)
                .onSuccess {
                    if (type == SourceType.DIRECT_STREAM) {
                        val channel = M3uChannel(
                            id = "src_${url.hashCode().toUInt()}",
                            name = name.trim(),
                            streamUrl = url.trim(),
                            group = "Custom",
                            sourceName = "My Sources"
                        )
                        _liveChannels.value = listOf(channel) + _liveChannels.value
                    }
                    _statusMessage.value = "Saved source '${name.trim()}'"
                }
                .onFailure { err ->
                    _statusMessage.value = err.message ?: "Failed to save source"
                }
        }
    }

    fun deleteSource(sourceId: String, sourceUrl: String = "", sourceType: String = "") {
        viewModelScope.launch {
            repository.deleteSource(sourceId)
                .onSuccess {
                    if (sourceType == SourceType.STREMIO_ADDON.name) {
                        _stremioAddons.value = _stremioAddons.value.filterNot { it.manifestUrl == sourceUrl }
                        syncedAddonUrls.remove(sourceUrl)
                        refreshRemoteCatalog()
                    }
                }
                .onFailure { err -> _statusMessage.value = err.message ?: "Failed to remove source" }
        }
    }

    fun createWatchParty(mediaTitle: String, streamUrl: String, posterUrl: String = "") {
        viewModelScope.launch {
            repository.createWatchParty(mediaTitle, streamUrl, posterUrl)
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
        viewModelScope.launch {
            repository.joinWatchParty(roomCode)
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
        viewModelScope.launch {
            repository.syncPartyPlayback(partyId, playbackState, positionMs)
                .onFailure { err -> _statusMessage.value = err.message ?: "Sync failed" }
        }
    }

    fun endOrLeaveParty(party: WatchParty) {
        viewModelScope.launch {
            repository.endOrLeaveParty(party)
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
        viewModelScope.launch {
            repository.sendPartyMessage(party, text)
                .onFailure { err -> _statusMessage.value = err.message ?: "Message failed to send" }
        }
    }
}
