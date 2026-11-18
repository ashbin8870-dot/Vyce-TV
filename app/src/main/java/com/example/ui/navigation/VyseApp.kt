package com.example.ui.navigation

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
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Groups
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
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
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
import com.example.R
import com.example.data.firebase.VyseRepository
import com.example.data.firebase.authStateFlow
import com.example.data.firebase.signOutUser
import com.example.data.model.MediaCategory
import com.example.data.model.MediaItemUi
import com.example.data.model.StreamKind
import com.example.data.model.UiState
import com.example.ui.player.PlayerScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.DiscoverScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.LiveTvScreen
import com.example.ui.screens.MediaDetailSheet
import com.example.ui.screens.WatchPartyScreen
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.TextSecondary
import com.example.ui.tv.rememberIsTvDevice
import com.example.ui.tv.tvFocusRing
import com.example.ui.viewmodel.VyseViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.serialization.Serializable

@Serializable data object DiscoverRoute
@Serializable data object LiveTvRoute
@Serializable data object WatchPartyRoute
@Serializable data object LibraryRoute

private data class NavTabItem<T : Any>(
    val route: T,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

@Composable
fun AppNavigation(auth: FirebaseAuth = Firebase.auth) {
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        AuthScreen(onAuthSuccess = { })
    } else {
        key(user.uid) {
            AuthenticatedVyseApp(
                currentUserId = user.uid,
                userDisplayName = user.displayName.orEmpty(),
                userEmail = user.email.orEmpty(),
                userPhotoUrl = user.photoUrl?.toString()
            )
        }
    }
}

@Composable
private fun AuthenticatedVyseApp(
    currentUserId: String,
    userDisplayName: String,
    userEmail: String,
    userPhotoUrl: String?
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: VyseViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                VyseViewModel(VyseRepository(db), currentUserId)
            }
        }
    )

    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    val stremioAddons by viewModel.stremioAddons.collectAsStateWithLifecycle()
    val stremioCatalogState by viewModel.stremioCatalogState.collectAsStateWithLifecycle()
    val detailStreamsState by viewModel.detailStreamsState.collectAsStateWithLifecycle()
    val torrentStatus by viewModel.torrentStatus.collectAsStateWithLifecycle()
    val torrentServerUrl by viewModel.torrentServerUrl.collectAsStateWithLifecycle()
    val liveChannels by viewModel.liveChannels.collectAsStateWithLifecycle()
    val watchlistState by viewModel.watchlistState.collectAsStateWithLifecycle()
    val watchProgressState by viewModel.watchProgressState.collectAsStateWithLifecycle()
    val sourcesState by viewModel.sourcesState.collectAsStateWithLifecycle()
    val myPartiesState by viewModel.myPartiesState.collectAsStateWithLifecycle()
    val activePartyState by viewModel.activePartyState.collectAsStateWithLifecycle()
    val activePartyMessagesState by viewModel.activePartyMessagesState.collectAsStateWithLifecycle()

    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val selectedCategory by viewModel.selectedCategory.collectAsStateWithLifecycle()
    val selectedDetail by viewModel.selectedDetail.collectAsStateWithLifecycle()
    val playbackRequest by viewModel.playbackRequest.collectAsStateWithLifecycle()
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

    val tabs = remember {
        listOf(
            NavTabItem(DiscoverRoute, "Discover", Icons.Filled.Explore, Icons.Outlined.Explore, "nav_discover"),
            NavTabItem(LiveTvRoute, "Live TV", Icons.Filled.LiveTv, Icons.Outlined.LiveTv, "nav_live_tv"),
            NavTabItem(WatchPartyRoute, "Party", Icons.Filled.Groups, Icons.Outlined.Groups, "nav_party"),
            NavTabItem(LibraryRoute, "Library", Icons.Filled.VideoLibrary, Icons.Outlined.VideoLibrary, "nav_library")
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

    Box(modifier = Modifier.fillMaxSize().background(ObsidianBg)) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = isTv || maxWidth >= 840.dp

            Scaffold(
                containerColor = ObsidianBg,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                snackbarHost = { SnackbarHost(snackbarHostState) },
                bottomBar = {
                    if (!useRail) {
                        NavigationBar(
                            containerColor = ObsidianSurface,
                            contentColor = ElectricCyan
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
                                        selectedIconColor = ObsidianBg,
                                        selectedTextColor = ElectricCyan,
                                        indicatorColor = ElectricCyan,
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
                            containerColor = ObsidianSurface,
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
                                        selectedIconColor = ObsidianBg,
                                        selectedTextColor = ElectricCyan,
                                        indicatorColor = ElectricCyan,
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
                                stremioCatalogState = stremioCatalogState,
                                watchProgressState = watchProgressState,
                                watchlistState = watchlistState,
                                searchQuery = searchQuery,
                                selectedCategory = selectedCategory,
                                onSearchQueryChange = viewModel::updateSearchQuery,
                                onSubmitSearch = viewModel::submitSearch,
                                onSelectCategory = viewModel::selectCategory,
                                onRefreshCatalog = { viewModel.refreshRemoteCatalog() },
                                onOpenDetail = viewModel::openDetail,
                                onPlayMedia = { item, pos -> viewModel.playMedia(item, pos) },
                                onToggleWatchlist = viewModel::toggleWatchlist
                            )
                        }

                        composable<LiveTvRoute> {
                            LiveTvScreen(
                                channels = liveChannels,
                                isImporting = isImportingM3u,
                                onPlayChannel = viewModel::playChannel,
                                onImportM3uUrl = viewModel::importM3uFromUrl,
                                onImportM3uContent = viewModel::importM3uFromContent
                            )
                        }

                        composable<WatchPartyRoute> {
                            WatchPartyScreen(
                                currentUserId = currentUserId,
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

                        composable<LibraryRoute> {
                            LibraryScreen(
                                userDisplayName = userDisplayName,
                                userEmail = userEmail,
                                userPhotoUrl = userPhotoUrl,
                                watchlistState = watchlistState,
                                sourcesState = sourcesState,
                                stremioAddons = stremioAddons,
                                isInstallingAddon = isInstallingAddon,
                                torrentServerUrl = torrentServerUrl,
                                onPlayLocalVideo = { uri ->
                                    viewModel.playDirectUrl("Local Device Video", uri.toString(), isLive = false)
                                },
                                onPlayTorrentBytes = { title, bytes ->
                                    viewModel.playTorrentSource(title, "local://torrent", torrentBytes = bytes)
                                },
                                onPlayWatchlistItem = { saved ->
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
                                            description = saved.subtitle.ifBlank { "Saved in your VyseTV Watchlist." },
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
                                onInstallStremioAddon = viewModel::installStremioAddon,
                                onSaveSource = { name, type, url ->
                                    viewModel.addCustomSource(name, type, url)
                                },
                                onDeleteSource = { src ->
                                    viewModel.deleteSource(src.id, src.url, src.sourceType)
                                },
                                onPlayDirectUrl = { title, url ->
                                    viewModel.playDirectUrl(title, url)
                                },
                                onPlayTorrentUrl = { title, url ->
                                    viewModel.playTorrentSource(title, url)
                                },
                                onPlayHtmlStream = { title, htmlOrUrl ->
                                    viewModel.playHtmlStream(title, htmlOrUrl)
                                },
                                onUpdateTorrentServerUrl = viewModel::updateTorrentServerUrl,
                                onSignOut = {
                                    signOutUser(credentialManager, scope)
                                }
                            )
                        }
                    }
                }
            }
        }

        // Media Detail Sheet
        val detailItem = selectedDetail
        if (detailItem != null) {
            val savedIds = (watchlistState as? UiState.Success)?.data?.map { it.mediaId }?.toSet() ?: emptySet()
            val isSaved = detailItem.id in savedIds || detailItem.id.replace(Regex("[^a-zA-Z0-9_\\-]"), "_") in savedIds
            val resumeMs = (watchProgressState as? UiState.Success)?.data
                ?.firstOrNull { it.mediaId == detailItem.id }?.positionMs ?: 0L

            MediaDetailSheet(
                item = detailItem,
                streamsState = detailStreamsState,
                isSavedInWatchlist = isSaved,
                resumePositionMs = resumeMs,
                onDismiss = viewModel::closeDetail,
                onPlay = { pos -> viewModel.playMedia(detailItem, pos) },
                onSelectStreamOption = { option -> viewModel.playStreamOption(detailItem, option) },
                onToggleWatchlist = { viewModel.toggleWatchlist(detailItem, isSaved) },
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
                onClose = viewModel::closePlayer,
                onSwitchHtmlToNative = viewModel::switchHtmlToNativeMedia3,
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
