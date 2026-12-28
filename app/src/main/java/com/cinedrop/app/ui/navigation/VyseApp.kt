package com.cinedrop.app.ui.navigation

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.cinedrop.app.R
import com.cinedrop.app.data.firebase.VyseRepository
import com.cinedrop.app.data.model.MediaCategory
import com.cinedrop.app.data.model.MediaItemUi
import com.cinedrop.app.data.model.StreamKind
import com.cinedrop.app.data.model.UiState
import com.cinedrop.app.data.remote.SharedPreferencesCineDropStore
import com.cinedrop.app.ui.player.PlayerScreen
import com.cinedrop.app.ui.screens.AddonsSettingsScreen
import com.cinedrop.app.ui.screens.AuthScreen
import com.cinedrop.app.ui.screens.DiscoverScreen
import com.cinedrop.app.ui.screens.LibraryScreen
import com.cinedrop.app.ui.screens.LiveTvScreen
import com.cinedrop.app.ui.screens.MediaDetailSheet
import com.cinedrop.app.ui.screens.WatchPartyScreen
import com.cinedrop.app.ui.theme.AmoledBlack
import com.cinedrop.app.ui.theme.AmoledSurface
import com.cinedrop.app.ui.theme.ElectricViolet
import com.cinedrop.app.ui.theme.SoftViolet
import com.cinedrop.app.ui.theme.TextSecondary
import com.cinedrop.app.ui.tv.rememberIsTvDevice
import com.cinedrop.app.ui.tv.tvFocusRing
import com.cinedrop.app.ui.viewmodel.VyseViewModel
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.serialization.Serializable

@Serializable data object DiscoverRoute
@Serializable data object LiveTvRoute
@Serializable data object LibraryRoute
@Serializable data object AddonsRoute
@Serializable data object WatchPartyRoute

private data class NavTabItem<T : Any>(
    val route: T,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

@Composable
fun AppNavigation() {
    val context = LocalContext.current
    val firebaseAvailable = remember(context) {
        runCatching { FirebaseApp.getApps(context).isNotEmpty() }.getOrDefault(false)
    }
    val signedInUid = remember(firebaseAvailable) {
        if (firebaseAvailable) runCatching { Firebase.auth.currentUser?.uid }.getOrNull() else null
    }
    var showOptionalAuthSheet by remember { mutableStateOf(false) }

    val viewModel: VyseViewModel = viewModel(
        key = signedInUid ?: "local_cinedrop",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val localStore = SharedPreferencesCineDropStore(app)
                val optionalRepo = if (firebaseAvailable && !signedInUid.isNullOrBlank()) {
                    runCatching {
                        val databaseId = app.getString(R.string.firestore_database_id)
                        VyseRepository(FirebaseFirestore.getInstance(databaseId))
                    }.getOrNull()
                } else {
                    null
                }
                VyseViewModel(
                    repository = optionalRepo,
                    currentUserId = signedInUid ?: "local_user",
                    localStore = localStore
                )
            }
        }
    )

    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    val installedAddons by viewModel.installedAddons.collectAsStateWithLifecycle()
    val stremioCatalogShelves by viewModel.stremioCatalogShelves.collectAsStateWithLifecycle()
    val stremioCatalogState by viewModel.stremioCatalogState.collectAsStateWithLifecycle()
    val addonDirectoryState by viewModel.addonDirectoryState.collectAsStateWithLifecycle()
    val detailMetaState by viewModel.detailMetaState.collectAsStateWithLifecycle()
    val selectedEpisodeId by viewModel.selectedEpisodeId.collectAsStateWithLifecycle()
    val detailStreamsState by viewModel.detailStreamsState.collectAsStateWithLifecycle()
    val detailAddonResults by viewModel.detailAddonResults.collectAsStateWithLifecycle()
    val detailSubtitles by viewModel.detailSubtitles.collectAsStateWithLifecycle()
    val torrentStatus by viewModel.torrentStatus.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val liveChannels by viewModel.liveChannels.collectAsStateWithLifecycle()
    val watchlistState by viewModel.watchlistState.collectAsStateWithLifecycle()
    val favoritesState by viewModel.favoritesState.collectAsStateWithLifecycle()
    val watchProgressState by viewModel.watchProgressState.collectAsStateWithLifecycle()
    val sourcesState by viewModel.sourcesState.collectAsStateWithLifecycle()
    val myPartiesState by viewModel.myPartiesState.collectAsStateWithLifecycle()
    val activePartyState by viewModel.activePartyState.collectAsStateWithLifecycle()
    val activePartyMessagesState by viewModel.activePartyMessagesState.collectAsStateWithLifecycle()

    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val selectedCategory by viewModel.selectedCategory.collectAsStateWithLifecycle()
    val selectedDetail by viewModel.selectedDetail.collectAsStateWithLifecycle()
    val playbackRequest by viewModel.playbackRequest.collectAsStateWithLifecycle()
    val externalLaunchRequest by viewModel.externalLaunchRequest.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val isImportingM3u by viewModel.isImportingM3u.collectAsStateWithLifecycle()
    val isInstallingAddon by viewModel.isInstallingAddon.collectAsStateWithLifecycle()

    LaunchedEffect(statusMessage) {
        val msg = statusMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    LaunchedEffect(externalLaunchRequest) {
        val ext = externalLaunchRequest ?: return@LaunchedEffect
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(Uri.parse(ext.url), ext.mimeType)
            putExtra("title", ext.title)
            if (ext.httpHeaders.isNotEmpty()) {
                val headersArray = ext.httpHeaders.flatMap { (k, v) -> listOf(k, v) }.toTypedArray()
                putExtra("headers", headersArray)
            }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            val chooser = Intent.createChooser(intent, "Open with external player")
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(chooser)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, "No external video player found on this device", Toast.LENGTH_LONG).show()
        }
        viewModel.clearExternalLaunchRequest()
    }

    val tabs = remember {
        listOf(
            NavTabItem(DiscoverRoute, "Discover", Icons.Filled.Explore, Icons.Outlined.Explore, "nav_discover"),
            NavTabItem(LiveTvRoute, "Live TV", Icons.Filled.LiveTv, Icons.Outlined.LiveTv, "nav_live_tv"),
            NavTabItem(LibraryRoute, "Library", Icons.Filled.VideoLibrary, Icons.Outlined.VideoLibrary, "nav_library"),
            NavTabItem(AddonsRoute, "Addons", Icons.Filled.Extension, Icons.Outlined.Extension, "nav_addons")
        )
    }

    val navigateToTab: (Any) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    val isTv = rememberIsTvDevice()
    val cloudPartyReady = firebaseAvailable && !signedInUid.isNullOrBlank()

    Box(modifier = Modifier.fillMaxSize().background(AmoledBlack)) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = isTv || maxWidth >= 840.dp

            Scaffold(
                containerColor = AmoledBlack,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                snackbarHost = { SnackbarHost(snackbarHostState) },
                bottomBar = {
                    if (!useRail) {
                        NavigationBar(
                            containerColor = AmoledSurface,
                            contentColor = ElectricViolet
                        ) {
                            tabs.forEach { tab ->
                                val selected = navBackStackEntry?.destination?.hasRoute(tab.route::class) == true
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateToTab(tab.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label
                                        )
                                    },
                                    label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = Color.White,
                                        selectedTextColor = SoftViolet,
                                        indicatorColor = ElectricViolet,
                                        unselectedIconColor = TextSecondary,
                                        unselectedTextColor = TextSecondary
                                    ),
                                    modifier = Modifier.testTag(tab.testTag)
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useRail) {
                        NavigationRail(
                            containerColor = AmoledSurface,
                            modifier = if (isTv) {
                                Modifier.padding(top = 16.dp, bottom = 16.dp, start = 16.dp)
                            } else {
                                Modifier.statusBarsPadding()
                            }
                        ) {
                            tabs.forEach { tab ->
                                val selected = navBackStackEntry?.destination?.hasRoute(tab.route::class) == true
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { navigateToTab(tab.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label
                                        )
                                    },
                                    label = { Text(tab.label) },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = Color.White,
                                        selectedTextColor = SoftViolet,
                                        indicatorColor = ElectricViolet,
                                        unselectedIconColor = TextSecondary,
                                        unselectedTextColor = TextSecondary
                                    ),
                                    modifier = Modifier
                                        .tvFocusRing(RoundedCornerShape(14.dp))
                                        .testTag(tab.testTag)
                                )
                            }
                        }
                    }

                    NavHost(
                        navController = navController,
                        startDestination = DiscoverRoute,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize()
                            .then(
                                if (isTv) {
                                    Modifier.padding(top = 12.dp, bottom = 12.dp, end = 12.dp)
                                } else {
                                    Modifier.statusBarsPadding()
                                }
                            )
                    ) {
                        composable<DiscoverRoute> {
                            DiscoverScreen(
                                openCinema = viewModel.openCinema,
                                openTorrents = viewModel.openTorrents,
                                openHtmlStreams = viewModel.openHtmlStreams,
                                liveChannels = liveChannels,
                                stremioCatalogShelves = stremioCatalogShelves,
                                stremioCatalogState = stremioCatalogState,
                                watchProgressState = watchProgressState,
                                watchlistState = watchlistState,
                                favoritesState = favoritesState,
                                searchQuery = searchQuery,
                                selectedCategory = selectedCategory,
                                watchNowBehavior = settings.resolvedWatchNowBehavior,
                                onSearchQueryChange = viewModel::updateSearchQuery,
                                onSubmitSearch = viewModel::submitSearch,
                                onSelectCategory = viewModel::selectCategory,
                                onRefreshCatalog = { viewModel.refreshRemoteCatalog() },
                                onOpenDetail = viewModel::openDetail,
                                onPlayMedia = { item, pos ->
                                    if (item.streamUrl.isNotBlank() || item.infoHash.isNotBlank()) {
                                        viewModel.playMedia(item, pos)
                                    } else {
                                        viewModel.watchNowAutoPlay(item, pos)
                                    }
                                },
                                onWatchNowAuto = { item, pos -> viewModel.watchNowAutoPlay(item, pos) },
                                onPlayChannel = { ch -> viewModel.playChannel(ch) },
                                onRemoveProgress = viewModel::removeWatchProgress,
                                onToggleWatchlist = viewModel::toggleWatchlist,
                                onToggleFavorite = viewModel::toggleFavorite,
                                onOpenAddonManager = { navigateToTab(AddonsRoute) }
                            )
                        }

                        composable<LiveTvRoute> {
                            LiveTvScreen(
                                channels = liveChannels,
                                isImporting = isImportingM3u,
                                onPlayChannel = { ch -> viewModel.playChannel(ch) },
                                onImportM3uUrl = viewModel::importM3uFromUrl,
                                onImportM3uContent = viewModel::importM3uFromContent
                            )
                        }

                        composable<LibraryRoute> {
                            LibraryScreen(
                                watchlistState = watchlistState,
                                favoritesState = favoritesState,
                                sourcesState = sourcesState,
                                activeAddonsCount = installedAddons.count { it.enabled },
                                onOpenAddonsManager = { navigateToTab(AddonsRoute) },
                                onPlayLocalVideo = { uri ->
                                    viewModel.playDirectUrl("Local Device Video", uri.toString(), isLive = false)
                                },
                                onPlayTorrentBytes = { title, bytes ->
                                    viewModel.playTorrentSource(title, "local://torrent", torrentBytes = bytes)
                                },
                                onOpenWatchlistItem = { saved ->
                                    val cat = MediaCategory.fromRaw(saved.category)
                                    val kind = when {
                                        cat == MediaCategory.TORRENT || saved.streamUrl.startsWith("magnet:", true) -> StreamKind.TORRENT
                                        cat == MediaCategory.HTML_STREAM -> StreamKind.HTML_PAGE
                                        else -> StreamKind.DIRECT_VIDEO
                                    }
                                    viewModel.openDetail(
                                        MediaItemUi(
                                            id = saved.mediaId,
                                            title = saved.title,
                                            subtitle = saved.subtitle,
                                            description = saved.subtitle.ifBlank { "Saved in your CineDrop Watchlist." },
                                            category = cat,
                                            posterUrl = saved.posterUrl,
                                            streamUrl = saved.streamUrl,
                                            streamKind = kind
                                        )
                                    )
                                },
                                onRemoveWatchlistItem = { saved ->
                                    viewModel.toggleWatchlist(
                                        MediaItemUi(
                                            id = saved.mediaId,
                                            title = saved.title,
                                            subtitle = saved.subtitle,
                                            description = "",
                                            category = MediaCategory.fromRaw(saved.category),
                                            posterUrl = saved.posterUrl,
                                            streamUrl = saved.streamUrl
                                        ),
                                        currentlySaved = true
                                    )
                                },
                                onOpenFavoriteItem = { fav ->
                                    viewModel.openDetail(fav.toMediaItemUi())
                                },
                                onRemoveFavoriteItem = { fav ->
                                    viewModel.toggleFavorite(fav.toMediaItemUi(), currentlyFavorite = true)
                                },
                                onSaveSource = { name, type, url ->
                                    viewModel.addCustomSource(name, type, url)
                                },
                                onDeleteSource = { src ->
                                    viewModel.deleteSource(src.id, src.url, src.sourceType)
                                },
                                onPlayDirectUrl = { title, url, forceExternal ->
                                    viewModel.playDirectUrl(title, url, forceExternal = forceExternal)
                                },
                                onPlayTorrentUrl = { title, url ->
                                    viewModel.playTorrentSource(title, url)
                                },
                                onPlayHtmlStream = { title, htmlOrUrl ->
                                    viewModel.playHtmlStream(title, htmlOrUrl)
                                }
                            )
                        }

                        composable<AddonsRoute> {
                            AddonsSettingsScreen(
                                installedAddons = installedAddons,
                                isInstallingAddon = isInstallingAddon,
                                addonDirectoryState = addonDirectoryState,
                                settings = settings,
                                cloudPartyAvailable = firebaseAvailable,
                                onImportStremioAddons = viewModel::importStremioAddons,
                                onToggleAddon = viewModel::toggleStremioAddon,
                                onMoveAddon = viewModel::moveStremioAddon,
                                onRefreshAddon = viewModel::refreshStremioAddon,
                                onRemoveAddon = viewModel::removeStremioAddon,
                                onLoadAddonDirectory = viewModel::loadAddonDirectory,
                                onSetPreferExternalPlayer = viewModel::setPreferExternalPlayer,
                                onSetWatchNowBehavior = viewModel::setWatchNowBehavior,
                                onSetPreferredSubtitleLang = viewModel::setPreferredSubtitleLang,
                                onUpdateTorrentServerUrl = viewModel::updateTorrentServerUrl,
                                onExportBackupJson = viewModel::exportBackupJson,
                                onRestoreBackupJson = viewModel::restoreBackupJson,
                                onOpenWatchParty = {
                                    if (cloudPartyReady) {
                                        navigateToTab(WatchPartyRoute)
                                    } else {
                                        showOptionalAuthSheet = true
                                    }
                                }
                            )
                        }

                        composable<WatchPartyRoute> {
                            WatchPartyScreen(
                                currentUserId = signedInUid ?: "local_user",
                                openCinema = viewModel.openCinema,
                                myPartiesState = myPartiesState,
                                activePartyState = activePartyState,
                                messagesState = activePartyMessagesState,
                                onCreateParty = viewModel::createWatchParty,
                                onJoinParty = viewModel::joinWatchParty,
                                onOpenParty = viewModel::openExistingParty,
                                onClosePartyView = viewModel::closeActivePartyView,
                                onSyncPlayback = viewModel::syncPartyPlayback,
                                onEndOrLeaveParty = viewModel::endOrLeaveParty,
                                onSendMessage = viewModel::sendPartyMessage
                            )
                        }
                    }
                }
            }
        }

        if (showOptionalAuthSheet && firebaseAvailable) {
            AuthScreen(
                onAuthSuccess = {
                    showOptionalAuthSheet = false
                    navigateToTab(WatchPartyRoute)
                }
            )
        }

        // Media Detail Sheet
        val detailItem = selectedDetail
        if (detailItem != null) {
            val savedIds = (watchlistState as? UiState.Success)?.data?.map { it.mediaId }?.toSet() ?: emptySet()
            val favIds = (favoritesState as? UiState.Success)?.data?.map { it.mediaId }?.toSet() ?: emptySet()
            val isSaved = detailItem.id in savedIds || detailItem.id.replace(Regex("[^a-zA-Z0-9_\\-]"), "_") in savedIds
            val isFavorite = detailItem.id in favIds
            val resumeMs = (watchProgressState as? UiState.Success)?.data
                ?.firstOrNull { it.mediaId == detailItem.id }?.positionMs ?: 0L

            MediaDetailSheet(
                item = detailItem,
                metaState = detailMetaState,
                selectedEpisodeId = selectedEpisodeId,
                streamsState = detailStreamsState,
                addonResults = detailAddonResults,
                subtitles = detailSubtitles,
                isSavedInWatchlist = isSaved,
                isFavorite = isFavorite,
                resumePositionMs = resumeMs,
                watchNowBehavior = settings.resolvedWatchNowBehavior,
                cloudPartyEnabled = cloudPartyReady,
                onDismiss = viewModel::closeDetail,
                onAutoPlay = { pos -> viewModel.watchNowAutoPlay(detailItem, pos, forceExternal = false) },
                onPlayExternal = { viewModel.watchNowAutoPlay(detailItem, 0L, forceExternal = true) },
                onChangeWatchNowBehavior = viewModel::setWatchNowBehavior,
                onSelectEpisode = viewModel::selectDetailEpisode,
                onSelectStreamOption = { option, forceExternal ->
                    viewModel.playStreamOption(detailItem, option, forceExternal = forceExternal)
                },
                onToggleWatchlist = { viewModel.toggleWatchlist(detailItem, isSaved) },
                onToggleFavorite = { viewModel.toggleFavorite(detailItem, isFavorite) },
                onOpenAddonImport = {
                    viewModel.closeDetail()
                    navigateToTab(AddonsRoute)
                },
                onHostParty = {
                    viewModel.closeDetail()
                    viewModel.createWatchParty(detailItem.title, detailItem.streamUrl, detailItem.posterUrl)
                    navigateToTab(WatchPartyRoute)
                }
            )
        }

        // Fullscreen Media3 / HTML5 Player Overlay
        val activePlayback = playbackRequest
        if (activePlayback != null) {
            PlayerScreen(
                request = activePlayback,
                torrentStatus = torrentStatus,
                preferredSubtitleLang = settings.preferredSubtitleLang,
                cloudPartyEnabled = cloudPartyReady,
                onClose = viewModel::closePlayer,
                onSwitchHtmlToNative = viewModel::switchHtmlToNativeMedia3,
                onOpenExternal = { req ->
                    viewModel.launchExternalPlayer(
                        title = req.title,
                        url = req.streamUrl,
                        httpHeaders = req.httpHeaders
                    )
                },
                onTryNextStream = if (activePlayback.fallbackStreams.isNotEmpty()) viewModel::tryNextPlaybackSource else null,
                onNextEpisode = if (activePlayback.nextEpisode != null) viewModel::playNextEpisode else null,
                onHostWatchParty = { req ->
                    viewModel.closePlayer()
                    viewModel.createWatchParty(req.title, req.streamUrl, req.posterUrl)
                    navigateToTab(WatchPartyRoute)
                },
                onSaveProgress = viewModel::savePlaybackProgress
            )
        }
    }
}
