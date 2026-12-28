package com.cinedrop.app.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.cinedrop.app.R
import com.cinedrop.app.data.model.M3uChannel
import com.cinedrop.app.data.model.MediaCategory
import com.cinedrop.app.data.model.MediaItemUi
import com.cinedrop.app.data.model.StreamKind
import com.cinedrop.app.data.model.UiState
import com.cinedrop.app.data.model.WatchProgress
import com.cinedrop.app.data.model.WatchlistItem
import com.cinedrop.app.data.remote.LocalMediaRecord
import com.cinedrop.app.data.remote.WatchNowBehavior
import com.cinedrop.app.ui.player.formatMediaDuration
import com.cinedrop.app.ui.theme.AmberCoral
import com.cinedrop.app.ui.theme.AmoledBlack
import com.cinedrop.app.ui.theme.AmoledCardBorder
import com.cinedrop.app.ui.theme.AmoledElevated
import com.cinedrop.app.ui.theme.AmoledSurface
import com.cinedrop.app.ui.theme.ElectricViolet
import com.cinedrop.app.ui.theme.SoftViolet
import com.cinedrop.app.ui.theme.TextSecondary
import com.cinedrop.app.ui.theme.WarmAmber
import com.cinedrop.app.ui.tv.rememberIsTvDevice
import com.cinedrop.app.ui.tv.tvFocusRing
import com.cinedrop.app.ui.tv.tvFocusableCard
import com.cinedrop.app.ui.viewmodel.StremioCatalogShelf

@Composable
fun DiscoverScreen(
    openCinema: List<MediaItemUi>,
    openTorrents: List<MediaItemUi>,
    openHtmlStreams: List<MediaItemUi>,
    liveChannels: List<M3uChannel>,
    stremioCatalogShelves: List<StremioCatalogShelf>,
    stremioCatalogState: UiState<List<MediaItemUi>>,
    watchProgressState: UiState<List<WatchProgress>>,
    watchlistState: UiState<List<WatchlistItem>>,
    favoritesState: UiState<List<LocalMediaRecord>>,
    searchQuery: String,
    selectedCategory: MediaCategory?,
    watchNowBehavior: WatchNowBehavior = WatchNowBehavior.ASK,
    onSearchQueryChange: (String) -> Unit,
    onSubmitSearch: () -> Unit,
    onSelectCategory: (MediaCategory?) -> Unit,
    onRefreshCatalog: () -> Unit,
    onOpenDetail: (MediaItemUi) -> Unit,
    onPlayMedia: (MediaItemUi, Long) -> Unit,
    onWatchNowAuto: (MediaItemUi, Long) -> Unit = onPlayMedia,
    onPlayChannel: (M3uChannel) -> Unit,
    onRemoveProgress: (String) -> Unit,
    onToggleWatchlist: (MediaItemUi, Boolean) -> Unit,
    onToggleFavorite: (MediaItemUi, Boolean) -> Unit,
    onOpenAddonManager: () -> Unit,
    modifier: Modifier = Modifier
) {
    val keyboard = LocalSoftwareKeyboardController.current
    val isTv = rememberIsTvDevice()
    val horizontalInset = if (isTv) 32.dp else 16.dp
    val savedIds = (watchlistState as? UiState.Success)?.data?.map { it.mediaId }?.toSet() ?: emptySet()
    val favoriteItems = (favoritesState as? UiState.Success)?.data.orEmpty()
    val favoriteIds = favoriteItems.map { it.mediaId }.toSet()
    val watchlistItems = (watchlistState as? UiState.Success)?.data.orEmpty()
    val progressList = (watchProgressState as? UiState.Success)?.data.orEmpty()

    var selectedAddonFilter by remember { mutableStateOf<String?>(null) }
    var heroWatchChoiceItem by remember { mutableStateOf<MediaItemUi?>(null) }

    val heroChoice = heroWatchChoiceItem
    if (heroChoice != null) {
        AlertDialog(
            onDismissRequest = { heroWatchChoiceItem = null },
            containerColor = AmoledSurface,
            titleContentColor = Color.White,
            textContentColor = TextSecondary,
            title = { Text("Watch Now • ${heroChoice.title}", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Pick how you want to start playback:",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Surface(
                        color = AmoledElevated,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, ElectricViolet.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
                            .tvFocusableCard(
                                shape = RoundedCornerShape(14.dp),
                                onClick = {
                                    heroWatchChoiceItem = null
                                    onWatchNowAuto(heroChoice, 0L)
                                }
                            )
                            .testTag("hero_watch_auto")
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Auto Play (Best Source)", style = MaterialTheme.typography.titleSmall, color = Color.White, fontWeight = FontWeight.Bold)
                            Text("Resolves top playable stream automatically with fallback", style = MaterialTheme.typography.bodySmall, color = SoftViolet)
                        }
                    }
                    Surface(
                        color = AmoledElevated,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, AmoledCardBorder, RoundedCornerShape(14.dp))
                            .tvFocusableCard(
                                shape = RoundedCornerShape(14.dp),
                                onClick = {
                                    heroWatchChoiceItem = null
                                    onOpenDetail(heroChoice)
                                }
                            )
                            .testTag("hero_watch_manual")
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Manual Play (Choose Source)", style = MaterialTheme.typography.titleSmall, color = Color.White, fontWeight = FontWeight.Bold)
                            Text("Open details to inspect addons and pick a stream manually", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { heroWatchChoiceItem = null }) {
                    Text("Close", color = TextSecondary)
                }
            }
        )
    }

    val addonNames = remember(stremioCatalogShelves) {
        stremioCatalogShelves.map { it.addonName }.distinct()
    }

    val filteredCinema = remember(openCinema, searchQuery) {
        if (searchQuery.isBlank()) openCinema else {
            openCinema.filter {
                it.title.contains(searchQuery, ignoreCase = true) ||
                    it.genres.any { g -> g.contains(searchQuery, ignoreCase = true) }
            }
        }
    }
    val filteredTorrents = remember(openTorrents, searchQuery) {
        if (searchQuery.isBlank()) openTorrents else {
            openTorrents.filter { it.title.contains(searchQuery, ignoreCase = true) }
        }
    }
    val filteredHtml = remember(openHtmlStreams, searchQuery) {
        if (searchQuery.isBlank()) openHtmlStreams else {
            openHtmlStreams.filter { it.title.contains(searchQuery, ignoreCase = true) }
        }
    }
    val matchingChannels = remember(liveChannels, searchQuery) {
        if (searchQuery.isBlank()) emptyList() else {
            liveChannels.filter {
                it.name.contains(searchQuery, ignoreCase = true) ||
                    it.group.contains(searchQuery, ignoreCase = true)
            }
        }
    }
    val matchingLibraryItems = remember(watchlistItems, favoriteItems, searchQuery) {
        if (searchQuery.isBlank()) emptyList() else {
            val fromFav = favoriteItems.map { it.toMediaItemUi() }
            val fromWatch = watchlistItems.map {
                MediaItemUi(
                    id = it.mediaId,
                    title = it.title,
                    subtitle = it.subtitle,
                    description = it.subtitle,
                    category = MediaCategory.fromRaw(it.category),
                    posterUrl = it.posterUrl,
                    streamUrl = it.streamUrl
                )
            }
            (fromFav + fromWatch).distinctBy { it.id }.filter {
                it.title.contains(searchQuery, ignoreCase = true)
            }
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(AmoledBlack),
        contentPadding = PaddingValues(
            top = if (isTv) 12.dp else 0.dp,
            bottom = if (isTv) 36.dp else 28.dp
        ),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        // Brand Header & Universal Search Bar
        item {
            Column(modifier = Modifier.padding(horizontal = horizontalInset, vertical = 12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(
                            painter = painterResource(id = R.drawable.img_cinedrop_logo),
                            contentDescription = "CineDrop",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .border(1.dp, ElectricViolet.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "CineDrop",
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "Your Entertainment. Your Way.",
                                style = MaterialTheme.typography.labelSmall,
                                color = SoftViolet
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        OutlinedButton(
                            onClick = onOpenAddonManager,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier
                                .tvFocusRing(RoundedCornerShape(10.dp))
                                .testTag("discover_addons_button")
                        ) {
                            Icon(Icons.Default.Extension, contentDescription = null, tint = SoftViolet, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Addons", style = MaterialTheme.typography.labelMedium, color = SoftViolet)
                        }
                        IconButton(
                            onClick = onRefreshCatalog,
                            modifier = Modifier
                                .tvFocusRing(CircleShape)
                                .testTag("discover_refresh_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Refresh catalogs",
                                tint = TextSecondary
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    placeholder = {
                        Text("Search movies, series, addons, channels…", color = TextSecondary)
                    },
                    leadingIcon = {
                        Icon(Icons.Default.Search, contentDescription = null, tint = ElectricViolet)
                    },
                    trailingIcon = {
                        if (searchQuery.isNotBlank()) {
                            IconButton(onClick = {
                                onSearchQueryChange("")
                                onSubmitSearch()
                            }) {
                                Icon(Icons.Default.Close, contentDescription = "Clear search", tint = TextSecondary)
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = {
                        keyboard?.hide()
                        onSubmitSearch()
                    }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ElectricViolet,
                        unfocusedBorderColor = AmoledCardBorder,
                        focusedContainerColor = AmoledSurface,
                        unfocusedContainerColor = AmoledSurface
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("discover_search_input")
                )

                Spacer(modifier = Modifier.height(12.dp))

                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val chips = listOf(
                        null to "All",
                        MediaCategory.MOVIE to "Movies",
                        MediaCategory.SERIES to "Series",
                        MediaCategory.LIVE_TV to "Live TV",
                        MediaCategory.TORRENT to "Torrents",
                        MediaCategory.HTML_STREAM to "HTML Streams"
                    )
                    items(chips) { (cat, label) ->
                        val selected = selectedCategory == cat
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectCategory(cat) },
                            label = { Text(label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ElectricViolet,
                                selectedLabelColor = Color.White,
                                containerColor = AmoledSurface,
                                labelColor = TextSecondary
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selected,
                                borderColor = AmoledCardBorder
                            ),
                            modifier = Modifier.tvFocusRing(RoundedCornerShape(10.dp))
                        )
                    }
                }
            }
        }

        // Featured Hero Pager (hidden during search so results appear right at the top)
        if (searchQuery.isBlank() && (selectedCategory == null || selectedCategory == MediaCategory.MOVIE)) {
            item {
                val heroItems = remember(stremioCatalogShelves, openCinema) {
                    val featuredStremio = stremioCatalogShelves
                        .flatMap { it.items }
                        .filter { it.bannerUrl.isNotBlank() || it.posterUrl.isNotBlank() }
                        .distinctBy { it.id }
                        .take(3)
                    (featuredStremio + openCinema)
                        .distinctBy { it.id }
                        .take(5)
                }
                val pagerState = rememberPagerState(pageCount = { heroItems.size })
                Column {
                    HorizontalPager(
                        state = pagerState,
                        contentPadding = PaddingValues(horizontal = horizontalInset),
                        pageSpacing = 12.dp
                    ) { page ->
                        val film = heroItems[page]
                        val isSaved = film.id in savedIds
                        val isFav = film.id in favoriteIds
                        HeroShowcaseCard(
                            item = film,
                            isSaved = isSaved,
                            isFavorite = isFav,
                            onPlay = {
                                when (watchNowBehavior) {
                                    WatchNowBehavior.ASK -> heroWatchChoiceItem = film
                                    WatchNowBehavior.AUTO_PLAY -> onWatchNowAuto(film, 0L)
                                    WatchNowBehavior.MANUAL_SELECT -> onOpenDetail(film)
                                }
                            },
                            onDetails = { onOpenDetail(film) },
                            onToggleWatchlist = { onToggleWatchlist(film, isSaved) },
                            onToggleFavorite = { onToggleFavorite(film, isFav) }
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        repeat(heroItems.size) { idx ->
                            val active = pagerState.currentPage == idx
                            Box(
                                modifier = Modifier
                                    .padding(horizontal = 4.dp)
                                    .height(6.dp)
                                    .width(if (active) 20.dp else 6.dp)
                                    .clip(CircleShape)
                                    .background(if (active) ElectricViolet else AmoledCardBorder)
                            )
                        }
                    }
                }
            }
        }

        // Universal Search: Matching Library & Live Channels
        if (searchQuery.isNotBlank() && matchingLibraryItems.isNotEmpty()) {
            item {
                Column {
                    SectionHeader(title = "From Your Library & Favorites", badge = "${matchingLibraryItems.size} MATCHES", horizontalInset = horizontalInset)
                    Spacer(modifier = Modifier.height(10.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = horizontalInset),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(matchingLibraryItems, key = { "lib_${it.id}" }) { item ->
                            PosterMediaCard(item = item, onClick = { onOpenDetail(item) })
                        }
                    }
                }
            }
        }

        if (searchQuery.isNotBlank() && matchingChannels.isNotEmpty()) {
            item {
                Column {
                    SectionHeader(title = "Matching Live TV Channels", badge = "${matchingChannels.size} LIVE", horizontalInset = horizontalInset)
                    Spacer(modifier = Modifier.height(10.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = horizontalInset),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(matchingChannels, key = { "ch_${it.id}" }) { ch ->
                            Surface(
                                color = AmoledSurface,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .width(210.dp)
                                    .tvFocusableCard(shape = RoundedCornerShape(14.dp), onClick = { onPlayChannel(ch) })
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.LiveTv, contentDescription = null, tint = SoftViolet)
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(ch.name, style = MaterialTheme.typography.titleSmall, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(ch.group, style = MaterialTheme.typography.labelSmall, color = TextSecondary, maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Continue Watching Shelf
        if (progressList.isNotEmpty() && selectedCategory == null && searchQuery.isBlank()) {
            item {
                Column {
                    SectionHeader(title = "Continue Watching", badge = "LOCAL SYNC", horizontalInset = horizontalInset)
                    Spacer(modifier = Modifier.height(10.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = horizontalInset),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(progressList, key = { it.mediaId }) { prog ->
                            ContinueWatchingCard(
                                progress = prog,
                                onResume = {
                                    onPlayMedia(
                                        MediaItemUi(
                                            id = prog.mediaId,
                                            title = prog.title,
                                            subtitle = "Resume • ${formatMediaDuration(prog.positionMs)}",
                                            description = "",
                                            category = MediaCategory.fromRaw(prog.category),
                                            posterUrl = prog.posterUrl,
                                            streamUrl = prog.streamUrl
                                        ),
                                        prog.positionMs
                                    )
                                },
                                onRemove = { onRemoveProgress(prog.mediaId) }
                            )
                        }
                    }
                }
            }
        }

        // Stremio Addon Catalogs Header & Addon Filter Chips
        if (selectedCategory == null ||
            selectedCategory == MediaCategory.MOVIE ||
            selectedCategory == MediaCategory.SERIES ||
            selectedCategory == MediaCategory.LIVE_TV
        ) {
            item {
                Column {
                    SectionHeader(
                        title = when (selectedCategory) {
                            MediaCategory.SERIES -> "Stremio Series Catalogs"
                            MediaCategory.LIVE_TV -> "Stremio Channel & Live Catalogs"
                            else -> "Stremio Addon Catalogs"
                        },
                        badge = "${addonNames.size} ADDON${if (addonNames.size == 1) "" else "S"}",
                        horizontalInset = horizontalInset
                    )
                    if (addonNames.size > 1) {
                        Spacer(modifier = Modifier.height(10.dp))
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = horizontalInset),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            item {
                                val selected = selectedAddonFilter == null
                                FilterChip(
                                    selected = selected,
                                    onClick = { selectedAddonFilter = null },
                                    label = { Text("All Addons") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = ElectricViolet,
                                        selectedLabelColor = Color.White,
                                        containerColor = AmoledSurface,
                                        labelColor = TextSecondary
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = selected,
                                        borderColor = AmoledCardBorder
                                    ),
                                    modifier = Modifier.tvFocusRing(RoundedCornerShape(10.dp))
                                )
                            }
                            items(addonNames, key = { "addon_filter_$it" }) { addonName ->
                                val selected = selectedAddonFilter == addonName
                                FilterChip(
                                    selected = selected,
                                    onClick = { selectedAddonFilter = addonName },
                                    label = { Text(addonName) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = ElectricViolet,
                                        selectedLabelColor = Color.White,
                                        containerColor = AmoledSurface,
                                        labelColor = TextSecondary
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = selected,
                                        borderColor = AmoledCardBorder
                                    ),
                                    modifier = Modifier.tvFocusRing(RoundedCornerShape(10.dp))
                                )
                            }
                        }
                    }
                }
            }

            val visibleShelves = stremioCatalogShelves
                .filter { selectedAddonFilter == null || it.addonName == selectedAddonFilter }
                .mapNotNull { shelf ->
                    val filtered = if (selectedCategory == null) {
                        shelf.items
                    } else {
                        shelf.items.filter { it.category == selectedCategory }
                    }.distinctBy { it.id }
                    if (filtered.isEmpty()) null else shelf.copy(items = filtered)
                }

            if (visibleShelves.isNotEmpty()) {
                items(visibleShelves, key = { it.key }) { shelf ->
                    Column {
                        SectionHeader(
                            title = "${shelf.addonName} • ${shelf.catalogName}",
                            badge = shelf.catalogType.uppercase(),
                            horizontalInset = horizontalInset
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = horizontalInset),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(shelf.items, key = { "${shelf.key}_${it.id}" }) { meta ->
                                PosterMediaCard(
                                    item = meta,
                                    onClick = { onOpenDetail(meta) }
                                )
                            }
                        }
                    }
                }
            }

            when (stremioCatalogState) {
                is UiState.Loading -> item { LoadingShelfPlaceholder() }
                is UiState.Error -> item {
                    ErrorShelfNotice(stremioCatalogState.message, horizontalInset, onRefreshCatalog)
                }
                is UiState.Success -> {
                    if (visibleShelves.isEmpty() && selectedCategory != MediaCategory.LIVE_TV) {
                        item {
                            EmptySectionNotice("No Stremio catalog items match this filter. Import or enable catalog addons in Addons.", horizontalInset)
                        }
                    }
                }
            }
        }

        // Live TV & Channels Shelf
        if (searchQuery.isBlank() && (selectedCategory == null || selectedCategory == MediaCategory.LIVE_TV)) {
            if (liveChannels.isNotEmpty() || selectedCategory == MediaCategory.LIVE_TV) {
                item {
                    Column {
                        SectionHeader(
                            title = "Live TV & Radio Channels",
                            badge = "${liveChannels.size} LIVE",
                            horizontalInset = horizontalInset
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        if (liveChannels.isEmpty()) {
                            EmptySectionNotice("No Live TV channels available. Import an M3U playlist or channel addon in Addons.", horizontalInset)
                        } else {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = horizontalInset),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(liveChannels.distinctBy { it.id }, key = { "home_ch_${it.id}" }) { ch ->
                                    Surface(
                                        color = AmoledSurface,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .width(220.dp)
                                            .tvFocusableCard(shape = RoundedCornerShape(14.dp), onClick = { onPlayChannel(ch) })
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(Icons.Default.LiveTv, contentDescription = null, tint = SoftViolet)
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(ch.name, style = MaterialTheme.typography.titleSmall, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text(ch.group, style = MaterialTheme.typography.labelSmall, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Open Cinema Shelf
        if (selectedCategory == null || selectedCategory == MediaCategory.MOVIE) {
            item {
                Column {
                    SectionHeader(title = "Open Cinema", badge = "DIRECT STREAM", horizontalInset = horizontalInset)
                    Spacer(modifier = Modifier.height(10.dp))
                    if (filteredCinema.isEmpty()) {
                        EmptySectionNotice("No open cinema films match \"$searchQuery\"", horizontalInset)
                    } else {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = horizontalInset),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(filteredCinema, key = { it.id }) { film ->
                                PosterMediaCard(
                                    item = film,
                                    onClick = { onOpenDetail(film) }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Torrent Streams Shelf
        if (selectedCategory == null || selectedCategory == MediaCategory.TORRENT) {
            item {
                Column {
                    SectionHeader(title = "Torrent Streams", badge = "MAGNET / P2P", horizontalInset = horizontalInset)
                    Spacer(modifier = Modifier.height(10.dp))
                    if (filteredTorrents.isEmpty()) {
                        EmptySectionNotice("No torrent streams match \"$searchQuery\"", horizontalInset)
                    } else {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = horizontalInset),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(filteredTorrents, key = { it.id }) { item ->
                                PosterMediaCard(
                                    item = item,
                                    onClick = { onOpenDetail(item) }
                                )
                            }
                        }
                    }
                }
            }
        }

        // HTML Streams Shelf
        if (selectedCategory == null || selectedCategory == MediaCategory.HTML_STREAM) {
            item {
                Column {
                    SectionHeader(title = "HTML5 Web Streams", badge = "EMBED / WEB", horizontalInset = horizontalInset)
                    Spacer(modifier = Modifier.height(10.dp))
                    if (filteredHtml.isEmpty()) {
                        EmptySectionNotice("No HTML streams match \"$searchQuery\"", horizontalInset)
                    } else {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = horizontalInset),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(filteredHtml, key = { it.id }) { item ->
                                PosterMediaCard(
                                    item = item,
                                    onClick = { onOpenDetail(item) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroShowcaseCard(
    item: MediaItemUi,
    isSaved: Boolean,
    isFavorite: Boolean,
    onPlay: () -> Unit,
    onDetails: () -> Unit,
    onToggleWatchlist: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(236.dp)
            .clip(RoundedCornerShape(22.dp))
            .border(1.dp, AmoledCardBorder, RoundedCornerShape(22.dp))
            .tvFocusRing(RoundedCornerShape(22.dp))
            .clickable { onDetails() }
    ) {
        AsyncImage(
            model = item.bannerUrl,
            contentDescription = item.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            AmoledBlack.copy(alpha = 0.55f),
                            AmoledBlack.copy(alpha = 0.96f)
                        )
                    )
                )
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(16.dp)
        ) {
            Surface(
                color = ElectricViolet.copy(alpha = 0.24f),
                shape = RoundedCornerShape(6.dp)
            ) {
                Text(
                    text = "${item.sourceLabel} • ${item.year}",
                    style = MaterialTheme.typography.labelSmall,
                    color = SoftViolet,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = item.title,
                style = MaterialTheme.typography.headlineSmall,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = item.description,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onPlay,
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet, contentColor = Color.White),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    modifier = Modifier
                        .tvFocusRing(RoundedCornerShape(12.dp))
                        .testTag("hero_play_${item.id}")
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Watch Now", fontWeight = FontWeight.Bold)
                }
                IconButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier
                        .size(46.dp)
                        .background(AmoledElevated.copy(alpha = 0.85f), CircleShape)
                        .border(1.dp, AmoledCardBorder, CircleShape)
                        .tvFocusRing(CircleShape)
                ) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = "Toggle favorite",
                        tint = if (isFavorite) AmberCoral else SoftViolet
                    )
                }
                IconButton(
                    onClick = onToggleWatchlist,
                    modifier = Modifier
                        .size(46.dp)
                        .background(AmoledElevated.copy(alpha = 0.85f), CircleShape)
                        .border(1.dp, AmoledCardBorder, CircleShape)
                        .tvFocusRing(CircleShape)
                ) {
                    Icon(
                        imageVector = if (isSaved) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                        contentDescription = "Toggle watchlist",
                        tint = ElectricViolet
                    )
                }
            }
        }
    }
}

@Composable
private fun ContinueWatchingCard(
    progress: WatchProgress,
    onResume: () -> Unit,
    onRemove: () -> Unit
) {
    val fraction = if (progress.durationMs > 0L) {
        (progress.positionMs.toFloat() / progress.durationMs.toFloat()).coerceIn(0.05f, 1f)
    } else 0.1f

    Surface(
        color = AmoledSurface,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .width(210.dp)
            .tvFocusableCard(
                shape = RoundedCornerShape(16.dp),
                onClick = onResume
            )
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(112.dp)
                    .background(AmoledElevated)
            ) {
                if (progress.posterUrl.isNotBlank()) {
                    AsyncImage(
                        model = progress.posterUrl,
                        contentDescription = progress.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(42.dp)
                        .background(AmoledBlack.copy(alpha = 0.78f), CircleShape)
                        .border(1.dp, ElectricViolet, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = "Resume", tint = ElectricViolet)
                }
                IconButton(
                    onClick = onRemove,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(30.dp)
                        .padding(4.dp)
                        .background(AmoledBlack.copy(alpha = 0.72f), CircleShape)
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Remove", tint = Color.White, modifier = Modifier.size(14.dp))
                }
            }
            LinearProgressIndicator(
                progress = { fraction },
                color = ElectricViolet,
                trackColor = AmoledCardBorder,
                modifier = Modifier.fillMaxWidth().height(3.dp)
            )
            Column(modifier = Modifier.padding(10.dp)) {
                Text(
                    text = progress.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${formatMediaDuration(progress.positionMs)} watched",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }
        }
    }
}

@Composable
private fun PosterMediaCard(
    item: MediaItemUi,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(150.dp)
            .tvFocusableCard(
                shape = RoundedCornerShape(18.dp),
                unfocusedBorderColor = Color.Transparent,
                unfocusedBorderWidth = 0.dp,
                onClick = onClick
            )
            .padding(4.dp)
            .testTag("media_card_${item.id}")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(196.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(AmoledElevated)
                .border(1.dp, AmoledCardBorder, RoundedCornerShape(16.dp))
        ) {
            if (item.posterUrl.isNotBlank()) {
                AsyncImage(
                    model = item.posterUrl,
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            if (item.rating.isNotBlank()) {
                Surface(
                    color = AmoledBlack.copy(alpha = 0.85f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Star, contentDescription = null, tint = WarmAmber, modifier = Modifier.size(12.dp))
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(item.rating, style = MaterialTheme.typography.labelSmall, color = Color.White)
                    }
                }
            }
            if (item.streamUrl.isNotBlank() || item.infoHash.isNotBlank()) {
                val badgeColor = when (item.streamKind) {
                    StreamKind.TORRENT -> AmberCoral
                    StreamKind.HTML_PAGE -> WarmAmber
                    StreamKind.DIRECT_VIDEO -> ElectricViolet
                }
                val badgeIcon = when (item.streamKind) {
                    StreamKind.TORRENT -> Icons.Default.CloudDownload
                    StreamKind.HTML_PAGE -> Icons.Default.Language
                    StreamKind.DIRECT_VIDEO -> Icons.Default.PlayArrow
                }
                Surface(
                    color = badgeColor,
                    shape = CircleShape,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .size(30.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(badgeIcon, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = item.title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = item.subtitle.ifBlank { item.durationLabel },
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SectionHeader(
    title: String,
    badge: String,
    horizontalInset: Dp = 16.dp
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalInset),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Surface(
            color = AmoledElevated,
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.border(1.dp, AmoledCardBorder, RoundedCornerShape(8.dp))
        ) {
            Text(
                text = badge,
                style = MaterialTheme.typography.labelSmall,
                color = SoftViolet,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
private fun LoadingShelfPlaceholder() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(150.dp),
        contentAlignment = Alignment.Center
    ) {
        CircularProgressIndicator(color = ElectricViolet, modifier = Modifier.size(30.dp))
    }
}

@Composable
private fun ErrorShelfNotice(
    message: String,
    horizontalInset: Dp,
    onRetry: () -> Unit
) {
    Surface(
        color = AmoledSurface,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalInset)
            .border(1.dp, AmoledCardBorder, RoundedCornerShape(14.dp))
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                modifier = Modifier.weight(1f)
            )
            TextButton(
                onClick = onRetry,
                modifier = Modifier.tvFocusRing(RoundedCornerShape(10.dp))
            ) {
                Text("Retry", color = SoftViolet)
            }
        }
    }
}

@Composable
private fun EmptySectionNotice(
    text: String,
    horizontalInset: Dp
) {
    Surface(
        color = AmoledSurface,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalInset)
            .border(1.dp, AmoledCardBorder, RoundedCornerShape(14.dp))
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
            modifier = Modifier.padding(14.dp)
        )
    }
}
