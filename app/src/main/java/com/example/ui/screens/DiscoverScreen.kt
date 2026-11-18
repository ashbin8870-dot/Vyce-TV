package com.example.ui.screens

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
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import com.example.R
import com.example.data.model.MediaCategory
import com.example.data.model.MediaItemUi
import com.example.data.model.StreamKind
import com.example.data.model.UiState
import com.example.data.model.WatchProgress
import com.example.data.model.WatchlistItem
import com.example.ui.player.formatMediaDuration
import com.example.ui.theme.AmberCoral
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianCardBorder
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarmAmber
import com.example.ui.tv.rememberIsTvDevice
import com.example.ui.tv.tvFocusRing
import com.example.ui.tv.tvFocusableCard

@Composable
fun DiscoverScreen(
    openCinema: List<MediaItemUi>,
    openTorrents: List<MediaItemUi>,
    openHtmlStreams: List<MediaItemUi>,
    stremioCatalogState: UiState<List<MediaItemUi>>,
    watchProgressState: UiState<List<WatchProgress>>,
    watchlistState: UiState<List<WatchlistItem>>,
    searchQuery: String,
    selectedCategory: MediaCategory?,
    onSearchQueryChange: (String) -> Unit,
    onSubmitSearch: () -> Unit,
    onSelectCategory: (MediaCategory?) -> Unit,
    onRefreshCatalog: () -> Unit,
    onOpenDetail: (MediaItemUi) -> Unit,
    onPlayMedia: (MediaItemUi, Long) -> Unit,
    onToggleWatchlist: (MediaItemUi, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val keyboard = LocalSoftwareKeyboardController.current
    val isTv = rememberIsTvDevice()
    val horizontalInset = if (isTv) 32.dp else 16.dp
    val savedIds = (watchlistState as? UiState.Success)?.data?.map { it.mediaId }?.toSet() ?: emptySet()
    val progressList = (watchProgressState as? UiState.Success)?.data.orEmpty()

    val filteredCinema = if (searchQuery.isBlank()) openCinema else {
        openCinema.filter {
            it.title.contains(searchQuery, ignoreCase = true) ||
                it.genres.any { g -> g.contains(searchQuery, ignoreCase = true) }
        }
    }
    val filteredTorrents = if (searchQuery.isBlank()) openTorrents else {
        openTorrents.filter { it.title.contains(searchQuery, ignoreCase = true) }
    }
    val filteredHtml = if (searchQuery.isBlank()) openHtmlStreams else {
        openHtmlStreams.filter { it.title.contains(searchQuery, ignoreCase = true) }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg),
        contentPadding = PaddingValues(
            top = if (isTv) 12.dp else 0.dp,
            bottom = if (isTv) 36.dp else 28.dp
        ),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        // Brand Header & Search Bar
        item {
            Column(modifier = Modifier.padding(horizontal = horizontalInset, vertical = 12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(
                            painter = painterResource(id = R.drawable.img_vysetv_logo),
                            contentDescription = "VyseTV",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "VyseTV",
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "Cinema • Stremio Addons • Torrents • HTML5",
                                style = MaterialTheme.typography.labelSmall,
                                color = ElectricCyan
                            )
                        }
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

                Spacer(modifier = Modifier.height(14.dp))

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    placeholder = {
                        Text("Search cinema, Stremio catalogs, torrents…", color = TextSecondary)
                    },
                    leadingIcon = {
                        Icon(Icons.Default.Search, contentDescription = null, tint = ElectricCyan)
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
                        focusedBorderColor = ElectricCyan,
                        unfocusedBorderColor = ObsidianCardBorder,
                        focusedContainerColor = ObsidianSurface,
                        unfocusedContainerColor = ObsidianSurface
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("discover_search_input")
                )

                Spacer(modifier = Modifier.height(12.dp))

                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val chips = listOf(
                        null to "All",
                        MediaCategory.MOVIE to "Cinema",
                        MediaCategory.SERIES to "Series",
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
                                selectedContainerColor = ElectricCyan,
                                selectedLabelColor = ObsidianBg,
                                containerColor = ObsidianSurface,
                                labelColor = TextSecondary
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selected,
                                borderColor = ObsidianCardBorder
                            ),
                            modifier = Modifier.tvFocusRing(RoundedCornerShape(10.dp))
                        )
                    }
                }
            }
        }

        // Featured Hero Pager
        if (selectedCategory == null || selectedCategory == MediaCategory.MOVIE) {
            item {
                val heroItems = openCinema.take(4)
                val pagerState = rememberPagerState(pageCount = { heroItems.size })
                Column {
                    HorizontalPager(
                        state = pagerState,
                        contentPadding = PaddingValues(horizontal = horizontalInset),
                        pageSpacing = 12.dp
                    ) { page ->
                        val film = heroItems[page]
                        val isSaved = film.id in savedIds
                        HeroShowcaseCard(
                            item = film,
                            isSaved = isSaved,
                            onPlay = { onPlayMedia(film, 0L) },
                            onDetails = { onOpenDetail(film) },
                            onToggleWatchlist = { onToggleWatchlist(film, isSaved) }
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
                                    .background(if (active) ElectricCyan else ObsidianCardBorder)
                            )
                        }
                    }
                }
            }
        }

        // Continue Watching Shelf
        if (progressList.isNotEmpty() && selectedCategory == null) {
            item {
                Column {
                    SectionHeader(title = "Continue Watching", badge = "SYNCED", horizontalInset = horizontalInset)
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
                                }
                            )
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

        // Stremio Addons Catalog Shelf (Movies & Series)
        if (selectedCategory == null || selectedCategory == MediaCategory.MOVIE || selectedCategory == MediaCategory.SERIES) {
            item {
                Column {
                    SectionHeader(
                        title = if (selectedCategory == MediaCategory.SERIES) "Stremio Series" else "Stremio Addon Catalogs",
                        badge = "STREMIO SDK",
                        horizontalInset = horizontalInset
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    when (stremioCatalogState) {
                        is UiState.Loading -> LoadingShelfPlaceholder()
                        is UiState.Error -> ErrorShelfNotice(stremioCatalogState.message, horizontalInset, onRefreshCatalog)
                        is UiState.Success -> {
                            val filteredStremio = if (selectedCategory == null) {
                                stremioCatalogState.data
                            } else {
                                stremioCatalogState.data.filter { it.category == selectedCategory }
                            }
                            if (filteredStremio.isEmpty()) {
                                EmptySectionNotice("No Stremio catalog items found for this filter", horizontalInset)
                            } else {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = horizontalInset),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    items(filteredStremio, key = { it.id }) { meta ->
                                        PosterMediaCard(
                                            item = meta,
                                            onClick = { onOpenDetail(meta) }
                                        )
                                    }
                                }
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
    onPlay: () -> Unit,
    onDetails: () -> Unit,
    onToggleWatchlist: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(236.dp)
            .clip(RoundedCornerShape(22.dp))
            .border(1.dp, ObsidianCardBorder, RoundedCornerShape(22.dp))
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
                            ObsidianBg.copy(alpha = 0.55f),
                            ObsidianBg.copy(alpha = 0.96f)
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
                color = ElectricCyan.copy(alpha = 0.22f),
                shape = RoundedCornerShape(6.dp)
            ) {
                Text(
                    text = "${item.sourceLabel} • ${item.year}",
                    style = MaterialTheme.typography.labelSmall,
                    color = ElectricCyan,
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
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = ObsidianBg),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    modifier = Modifier
                        .tvFocusRing(RoundedCornerShape(12.dp))
                        .testTag("hero_play_${item.id}")
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Play Now", fontWeight = FontWeight.Bold)
                }
                IconButton(
                    onClick = onToggleWatchlist,
                    modifier = Modifier
                        .size(48.dp)
                        .background(ObsidianElevated.copy(alpha = 0.85f), CircleShape)
                        .border(1.dp, ObsidianCardBorder, CircleShape)
                        .tvFocusRing(CircleShape)
                ) {
                    Icon(
                        imageVector = if (isSaved) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                        contentDescription = "Toggle watchlist",
                        tint = ElectricCyan
                    )
                }
            }
        }
    }
}

@Composable
private fun ContinueWatchingCard(
    progress: WatchProgress,
    onResume: () -> Unit
) {
    val fraction = if (progress.durationMs > 0L) {
        (progress.positionMs.toFloat() / progress.durationMs.toFloat()).coerceIn(0.05f, 1f)
    } else 0.1f

    Surface(
        color = ObsidianSurface,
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
                    .background(ObsidianElevated)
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
                        .background(ObsidianBg.copy(alpha = 0.78f), CircleShape)
                        .border(1.dp, ElectricCyan, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = "Resume", tint = ElectricCyan)
                }
            }
            LinearProgressIndicator(
                progress = { fraction },
                color = ElectricCyan,
                trackColor = ObsidianCardBorder,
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
                .background(ObsidianElevated)
                .border(1.dp, ObsidianCardBorder, RoundedCornerShape(16.dp))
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
                    color = ObsidianBg.copy(alpha = 0.85f),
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
                    StreamKind.DIRECT_VIDEO -> ElectricCyan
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
                        Icon(badgeIcon, contentDescription = null, tint = ObsidianBg, modifier = Modifier.size(18.dp))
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
            color = MaterialTheme.colorScheme.onBackground
        )
        Surface(
            color = ObsidianElevated,
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.border(1.dp, ObsidianCardBorder, RoundedCornerShape(8.dp))
        ) {
            Text(
                text = badge,
                style = MaterialTheme.typography.labelSmall,
                color = ElectricCyan,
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
        CircularProgressIndicator(color = ElectricCyan, modifier = Modifier.size(30.dp))
    }
}

@Composable
private fun ErrorShelfNotice(
    message: String,
    horizontalInset: Dp,
    onRetry: () -> Unit
) {
    Surface(
        color = ObsidianSurface,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalInset)
            .border(1.dp, ObsidianCardBorder, RoundedCornerShape(14.dp))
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
                Text("Retry", color = ElectricCyan)
            }
        }
    }
}

@Composable
private fun EmptySectionNotice(
    text: String,
    horizontalInset: Dp
) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = TextSecondary,
        modifier = Modifier.padding(horizontal = horizontalInset, vertical = 12.dp)
    )
}
