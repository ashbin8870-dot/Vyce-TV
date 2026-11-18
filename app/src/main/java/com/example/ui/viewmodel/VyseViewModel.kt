package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.VyseRepository
import com.example.data.model.AudioChapter
import com.example.data.model.M3uChannel
import com.example.data.model.MediaCategory
import com.example.data.model.MediaItemUi
import com.example.data.model.MediaSourceConfig
import com.example.data.model.PartyMessage
import com.example.data.model.PlaybackState
import com.example.data.model.SourceType
import com.example.data.model.UiState
import com.example.data.model.WatchParty
import com.example.data.model.WatchProgress
import com.example.data.model.WatchlistItem
import com.example.data.remote.AniListService
import com.example.data.remote.CuratedCatalog
import com.example.data.remote.LibriVoxService
import com.example.data.remote.M3uParser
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
    val isLive: Boolean = false,
    val initialPositionMs: Long = 0L,
    val chapters: List<AudioChapter> = emptyList(),
    val activeChapterIndex: Int = 0,
    val partyId: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class VyseViewModel(
    private val repository: VyseRepository,
    val currentUserId: String,
    private val aniListService: AniListService = AniListService(),
    private val libriVoxService: LibriVoxService = LibriVoxService(),
    private val m3uParser: M3uParser = M3uParser()
) : ViewModel() {

    private companion object {
        const val TAG = "VyseVM"
        const val STOP_TIMEOUT_MS = 5000L
    }

    val openCinema: List<MediaItemUi> = CuratedCatalog.openCinemaFilms

    private val _animeState = MutableStateFlow<UiState<List<MediaItemUi>>>(UiState.Loading)
    val animeState: StateFlow<UiState<List<MediaItemUi>>> = _animeState.asStateFlow()

    private val _audiobooksState = MutableStateFlow<UiState<List<MediaItemUi>>>(UiState.Loading)
    val audiobooksState: StateFlow<UiState<List<MediaItemUi>>> = _audiobooksState.asStateFlow()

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

    init {
        viewModelScope.launch {
            repository.ensureUserProfile()
        }
        refreshRemoteCatalog()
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
            _animeState.value = UiState.Loading
            aniListService.fetchTrendingAnime(query)
                .onSuccess { _animeState.value = UiState.Success(it) }
                .onFailure { _animeState.value = UiState.Error(it.message ?: "Unable to reach AniList") }
        }
        viewModelScope.launch {
            _audiobooksState.value = UiState.Loading
            libriVoxService.fetchPublicAudiobooks(query)
                .onSuccess { _audiobooksState.value = UiState.Success(it) }
                .onFailure { _audiobooksState.value = UiState.Error(it.message ?: "Unable to reach LibriVox") }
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

    fun playMedia(item: MediaItemUi, startPositionMs: Long = 0L, chapterIndex: Int = 0) {
        val targetStream = if (item.chapters.isNotEmpty()) {
            item.chapters.getOrNull(chapterIndex)?.streamUrl ?: item.streamUrl
        } else {
            item.streamUrl
        }
        if (targetStream.isBlank()) {
            _statusMessage.value = "Metadata only — no direct stream URL for this title"
            return
        }
        _selectedDetail.value = null
        _playbackRequest.value = PlaybackRequest(
            mediaId = item.id,
            title = item.title,
            subtitle = if (item.chapters.isNotEmpty()) {
                item.chapters.getOrNull(chapterIndex)?.title ?: item.subtitle
            } else item.subtitle,
            streamUrl = targetStream,
            posterUrl = item.posterUrl,
            category = item.category,
            isLive = item.isLive,
            initialPositionMs = startPositionMs,
            chapters = item.chapters,
            activeChapterIndex = chapterIndex
        )
    }

    fun playChannel(channel: M3uChannel) {
        _playbackRequest.value = PlaybackRequest(
            mediaId = channel.id,
            title = channel.name,
            subtitle = "${channel.group} • ${channel.sourceName}",
            streamUrl = channel.streamUrl,
            posterUrl = channel.logoUrl,
            category = MediaCategory.LIVE_TV,
            isLive = true
        )
    }

    fun playDirectUrl(title: String, url: String, isLive: Boolean = false) {
        val cleanUrl = url.trim()
        if (cleanUrl.isBlank()) {
            _statusMessage.value = "Enter a valid stream URL"
            return
        }
        _playbackRequest.value = PlaybackRequest(
            mediaId = "custom_${cleanUrl.hashCode().toUInt()}",
            title = title.ifBlank { "Custom Stream" },
            subtitle = "Direct Stream",
            streamUrl = cleanUrl,
            posterUrl = "",
            category = MediaCategory.CUSTOM,
            isLive = isLive
        )
    }

    fun switchChapter(index: Int) {
        val current = _playbackRequest.value ?: return
        val chapter = current.chapters.getOrNull(index) ?: return
        _playbackRequest.value = current.copy(
            streamUrl = chapter.streamUrl,
            subtitle = chapter.title,
            initialPositionMs = 0L,
            activeChapterIndex = index
        )
    }

    fun closePlayer() {
        _playbackRequest.value = null
    }

    fun savePlaybackProgress(positionMs: Long, durationMs: Long) {
        val req = _playbackRequest.value ?: return
        if (req.isLive || req.mediaId.isBlank() || durationMs <= 0L) return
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

    fun deleteSource(sourceId: String) {
        viewModelScope.launch {
            repository.deleteSource(sourceId)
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
