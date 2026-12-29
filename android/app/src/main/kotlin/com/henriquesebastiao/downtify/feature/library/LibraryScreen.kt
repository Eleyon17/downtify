package com.henriquesebastiao.downtify.feature.library

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconButtonShapes
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ListItemShapes
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.henriquesebastiao.downtify.R
import com.henriquesebastiao.downtify.core.data.settings.LibraryLayout
import com.henriquesebastiao.downtify.core.data.settings.LibrarySort
import com.henriquesebastiao.downtify.core.designsystem.component.CircleButton
import com.henriquesebastiao.downtify.core.designsystem.component.DowntifyIcons
import com.henriquesebastiao.downtify.core.designsystem.component.EmptyState
import com.henriquesebastiao.downtify.core.designsystem.component.IconAvatar
import com.henriquesebastiao.downtify.core.designsystem.component.PhonePreviews
import com.henriquesebastiao.downtify.core.designsystem.component.PillTabs
import com.henriquesebastiao.downtify.core.designsystem.component.ScrollbarTouchWidth
import com.henriquesebastiao.downtify.core.designsystem.component.VerticalScrollbar
import com.henriquesebastiao.downtify.core.designsystem.theme.DowntifyShape
import com.henriquesebastiao.downtify.core.designsystem.theme.DowntifyTheme
import com.henriquesebastiao.downtify.core.designsystem.theme.ListStyle
import com.henriquesebastiao.downtify.core.designsystem.theme.Spacing
import com.henriquesebastiao.downtify.core.model.Track
import com.henriquesebastiao.downtify.core.network.ServerUrls
import com.henriquesebastiao.downtify.feature.trash.LocalMoveToTrash
import com.henriquesebastiao.downtify.ui.common.ArtistCard
import com.henriquesebastiao.downtify.ui.common.CoverCard
import com.henriquesebastiao.downtify.ui.common.CoverItem
import com.henriquesebastiao.downtify.ui.common.LocalBottomBarsInset
import com.henriquesebastiao.downtify.ui.common.LocalCoverUrls
import com.henriquesebastiao.downtify.ui.common.PreviewData
import com.henriquesebastiao.downtify.ui.common.TrackActions
import com.henriquesebastiao.downtify.ui.common.TrackItem
import com.henriquesebastiao.downtify.ui.common.UserAvatarStack
import com.henriquesebastiao.downtify.ui.common.albumSubtitle
import com.henriquesebastiao.downtify.ui.common.artistSubtitle
import com.henriquesebastiao.downtify.ui.common.plusBottomBars
import com.henriquesebastiao.downtify.ui.common.songsCount

/** Where the library can navigate to. */
data class LibraryNavigation(
    val onSearch: () -> Unit = {},
    val onAlbum: (String) -> Unit = {},
    val onArtist: (String) -> Unit = {},
    val onPlaylist: (String) -> Unit = {},
    val onLiked: () -> Unit = {},
    val onSimilar: (artist: String, title: String) -> Unit = { _, _ -> },
)

@Composable
fun LibraryRoute(
    navigation: LibraryNavigation,
    modifier: Modifier = Modifier,
    viewModel: LibraryViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var trackForPlaylist by remember { mutableStateOf<Track?>(null) }
    if (trackForPlaylist != null) {
        val target = trackForPlaylist!!
        val editablePlaylists = state.playlists
            .mapNotNull { it.playlist }
            .filter { !it.blend && !it.liked && (it.canEdit || it.isOwner) }
        AlertDialog(
            onDismissRequest = { trackForPlaylist = null },
            title = { Text("Add to playlist") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    if (editablePlaylists.isEmpty()) {
                        Text("No editable playlists found.")
                    } else {
                        editablePlaylists.forEach { pl ->
                            Surface(
                                onClick = {
                                    viewModel.addTrackToPlaylist(pl.name, target)
                                    trackForPlaylist = null
                                },
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    pl.title,
                                    style = MaterialTheme.typography.bodyLarge,
                                    modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.sm),
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { trackForPlaylist = null }) {
                    Text(stringResource(R.string.action_close))
                }
            },
        )
    }
    LibraryScreen(
        state = state,
        navigation = navigation,
        onSelectTab = viewModel::selectTab,
        onSort = viewModel::setSort,
        onSortDescending = viewModel::setSortDescending,
        onToggleLayout = viewModel::toggleLayout,
        onShuffle = viewModel::shuffle,
        onRefresh = viewModel::refresh,
        onPlaySong = viewModel::playSong,
        onCreatePlaylist = viewModel::createPlaylist,
        onToggleHiddenPlaylists = viewModel::toggleShowHiddenPlaylists,
        onUnhidePlaylist = viewModel::unhidePlaylist,
        trackActions = TrackActions(
            onToggleLike = viewModel::toggleLike,
            onAddToQueue = viewModel::addToQueue,
            onGoToAlbum = { navigation.onAlbum(it.albumId) },
            onGoToArtist = { navigation.onArtist(it.artistId) },
            onFindSimilar = { artist, title -> navigation.onSimilar(artist, title) },
            onAddToPlaylist = { trackForPlaylist = it },
            onShare = { track ->
                viewModel.shareTrack(track) { url ->
                    val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(android.content.Intent.EXTRA_TEXT, url)
                    }
                    runCatching {
                        context.startActivity(android.content.Intent.createChooser(send, "Share track"))
                    }
                }
            },
            onMoveToTrash = LocalMoveToTrash.current,
        ),
        modifier = modifier,
    )
}

/**
 * The library, after PixelPlayer's: the title on one row with its button, the pill tabs, and the
 * content on its own panel with a scrollbar down its end.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun LibraryScreen(
    state: LibraryUiState,
    navigation: LibraryNavigation,
    onSelectTab: (LibraryTab) -> Unit,
    onSort: (LibrarySort) -> Unit,
    onToggleLayout: () -> Unit,
    onRefresh: () -> Unit,
    onPlaySong: (Int) -> Unit,
    onShuffle: () -> Unit = {},
    onSortDescending: (Boolean) -> Unit = {},
    onCreatePlaylist: (String, Boolean) -> Unit = { _, _ -> },
    onToggleHiddenPlaylists: () -> Unit = {},
    onUnhidePlaylist: (String) -> Unit = {},
    modifier: Modifier = Modifier,
    trackActions: TrackActions = TrackActions(),
) {
    val scheme = MaterialTheme.colorScheme
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var searchOpen by rememberSaveable { mutableStateOf(false) }

    val filteredAlbums = remember(state.albums, searchQuery) {
        if (searchQuery.isBlank()) {
            state.albums
        } else {
            state.albums.filter {
                it.title.contains(searchQuery, ignoreCase = true) ||
                    it.artist.contains(searchQuery, ignoreCase = true)
            }
        }
    }
    val filteredArtists = remember(state.artists, searchQuery) {
        if (searchQuery.isBlank()) state.artists
        else state.artists.filter { it.name.contains(searchQuery, ignoreCase = true) }
    }
    val filteredPlaylists = remember(state.playlists, searchQuery) {
        if (searchQuery.isBlank()) state.playlists
        else state.playlists.filter { (it.playlist?.title ?: "Liked songs").contains(searchQuery, ignoreCase = true) }
    }
    val filteredSongs = remember(state.songs, searchQuery) {
        if (searchQuery.isBlank()) {
            state.songs
        } else {
            state.songs.filter {
                it.displayTitle.contains(searchQuery, ignoreCase = true) ||
                    it.displayArtist.contains(searchQuery, ignoreCase = true) ||
                    it.album.contains(searchQuery, ignoreCase = true)
            }
        }
    }
    val displayState = state.copy(
        albums = filteredAlbums,
        artists = filteredArtists,
        playlists = filteredPlaylists,
        songs = filteredSongs,
    )

    Scaffold(
        modifier = modifier,
        contentWindowInsets = WindowInsets(0),
        topBar = {
            // One wash of primary behind the title and the tabs, fading into the surface.
            val wash = Brush.verticalGradient(
                listOf(scheme.primary.copy(alpha = TINT_ALPHA).compositeOver(scheme.surface), scheme.surface),
            )
            Column(Modifier.background(wash)) {
                Header(
                    searchOpen = searchOpen,
                    searchQuery = searchQuery,
                    onSearchToggle = {
                        searchOpen = !searchOpen
                        if (!searchOpen) searchQuery = ""
                    },
                    onQueryChange = { searchQuery = it },
                )
                PillTabs(
                    tabs = LibraryTab.entries.map { stringResource(it.label) },
                    selectedIndex = LibraryTab.entries.indexOf(state.tab),
                    onSelect = { onSelectTab(LibraryTab.entries[it]) },
                )
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            // The content sits on its own panel under the tinted header, as the v3 library draws it.
            Surface(
                color = scheme.surfaceContainerLowest,
                shape = RoundedCornerShape(topStart = PANEL_CORNER, topEnd = PANEL_CORNER),
                modifier = Modifier.fillMaxSize().padding(top = Spacing.xs),
            ) {
                Column {
                    Toolbar(
                        state = displayState,
                        onSort = onSort,
                        onSortDescending = onSortDescending,
                        onToggleLayout = onToggleLayout,
                        onShuffle = onShuffle,
                        onCreatePlaylist = onCreatePlaylist,
                        onToggleHiddenPlaylists = onToggleHiddenPlaylists,
                    )
                    PullToRefreshBox(
                        isRefreshing = state.refreshing,
                        onRefresh = onRefresh,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        val offlineTabEmpty = state.isOffline && when (state.tab) {
                            LibraryTab.Albums -> displayState.albums.isEmpty()
                            LibraryTab.Artists -> displayState.artists.isEmpty()
                            LibraryTab.Playlists -> displayState.playlists.isEmpty()
                            LibraryTab.Songs -> displayState.songs.isEmpty()
                        }
                        when {
                            state.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                LoadingIndicator()
                            }

                            offlineTabEmpty -> {
                                EmptyState(
                                    icon = DowntifyIcons.Offline,
                                    title = stringResource(R.string.offline_empty_title),
                                    body = stringResource(R.string.offline_empty_body),
                                )
                            }

                            searchQuery.isNotBlank() -> {
                                LibrarySearchResults(
                                    state = displayState,
                                    currentTab = state.tab,
                                    navigation = navigation,
                                    onPlaySong = onPlaySong,
                                    trackActions = trackActions,
                                )
                            }

                            else -> when (state.tab) {
                                LibraryTab.Albums -> Albums(displayState, navigation)
                                LibraryTab.Artists -> Artists(displayState, navigation)
                                LibraryTab.Playlists -> Playlists(
                                    state = displayState,
                                    navigation = navigation,
                                    onUnhide = onUnhidePlaylist,
                                )
                                LibraryTab.Songs -> Songs(displayState, onPlaySong, trackActions)
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * The title in 36 sp bold primary on the row of its search button.
 * Tapping search expands an in-library filter that only searches what is stored/downloaded.
 */
@Composable
private fun Header(
    searchOpen: Boolean,
    searchQuery: String,
    onSearchToggle: () -> Unit,
    onQueryChange: (String) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    if (searchOpen) {
        Row(
            Modifier
                .fillMaxWidth()
                .windowInsetsPadding(TopAppBarDefaults.windowInsets)
                .padding(start = Spacing.md, end = Spacing.sm, top = Spacing.xs, bottom = Spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onQueryChange,
                placeholder = {
                    Text(
                        "Search library…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                    )
                },
                singleLine = true,
                leadingIcon = {
                    Icon(
                        painter = painterResource(DowntifyIcons.Search),
                        contentDescription = null,
                        tint = scheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = { onQueryChange("") },
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(
                                painter = painterResource(DowntifyIcons.Close),
                                contentDescription = stringResource(R.string.action_close),
                                tint = scheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                },
                shape = CircleShape,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = scheme.surfaceContainerHigh,
                    unfocusedContainerColor = scheme.surfaceContainerHigh,
                    focusedBorderColor = scheme.primary.copy(alpha = 0.5f),
                    unfocusedBorderColor = Color.Transparent,
                ),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp),
            )
            TextButton(
                onClick = onSearchToggle,
                colors = ButtonDefaults.textButtonColors(contentColor = scheme.primary),
            ) {
                Text(
                    text = stringResource(R.string.action_cancel),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    } else {
        Row(
            Modifier
                .fillMaxWidth()
                .windowInsetsPadding(TopAppBarDefaults.windowInsets)
                .padding(start = Spacing.xl, end = Spacing.md, top = Spacing.sm, bottom = Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.library_title),
                style = MaterialTheme.typography.displayMedium,
                color = scheme.primary,
                maxLines = 1,
                autoSize = TextAutoSize.StepBased(
                    minFontSize = 24.sp,
                    maxFontSize = MaterialTheme.typography.displayMedium.fontSize,
                    stepSize = 2.sp,
                ),
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            CircleButton(
                DowntifyIcons.Search,
                stringResource(R.string.library_search),
                onSearchToggle,
                containerColor = scheme.surfaceContainerHigh,
                contentColor = scheme.onSurface,
            )
        }
    }
}

/**
 * Shuffle at the start, on every tab (see [shufflePick]); at the end, as icons, list or grid
 * (covers) and the sort, which opens [SortSheet]. Side by side they're one connected button group.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Toolbar(
    state: LibraryUiState,
    onSort: (LibrarySort) -> Unit,
    onSortDescending: (Boolean) -> Unit,
    onToggleLayout: () -> Unit,
    onShuffle: () -> Unit,
    onCreatePlaylist: (String, Boolean) -> Unit = { _, _ -> },
    onToggleHiddenPlaylists: () -> Unit = {},
) {
    var sorting by rememberSaveable { mutableStateOf(false) }
    var showCreateDialog by rememberSaveable { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme
    if (showCreateDialog) {
        var newName by rememberSaveable { mutableStateOf("") }
        var isPublic by rememberSaveable { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("New Playlist") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text("Playlist name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = isPublic, onCheckedChange = { isPublic = it })
                        Text("Public playlist", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = newName.isNotBlank(),
                    onClick = {
                        showCreateDialog = false
                        onCreatePlaylist(newName.trim(), isPublic)
                    },
                ) {
                    Text("Create")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
    Row(
        Modifier.fillMaxWidth().padding(start = Spacing.lg, end = Spacing.lg, top = Spacing.md, bottom = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when (state.tab) {
            LibraryTab.Songs -> {
                val height = ButtonDefaults.MediumContainerHeight
                Button(
                    onClick = onShuffle,
                    enabled = state.canShuffle,
                    shapes = ButtonDefaults.shapesFor(height),
                    contentPadding = ButtonDefaults.contentPaddingFor(height),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = scheme.tertiaryContainer,
                        contentColor = scheme.onTertiaryContainer,
                    ),
                    modifier = Modifier.heightIn(min = height),
                ) {
                    Icon(painterResource(DowntifyIcons.Shuffle), contentDescription = null)
                    Spacer(Modifier.size(Spacing.sm))
                    Text(stringResource(R.string.collection_shuffle), style = MaterialTheme.typography.titleMedium)
                }
            }
            LibraryTab.Playlists -> {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        onClick = { showCreateDialog = true },
                        shape = CircleShape,
                        color = scheme.surfaceContainerHigh,
                        contentColor = scheme.onSurface,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = Spacing.md, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                painter = painterResource(DowntifyIcons.Add),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = scheme.primary,
                            )
                            Text(
                                text = "New playlist",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                    Surface(
                        onClick = onToggleHiddenPlaylists,
                        shape = CircleShape,
                        color = if (state.showHiddenPlaylists) {
                            scheme.secondaryContainer
                        } else {
                            scheme.surfaceContainerHigh
                        },
                        contentColor = if (state.showHiddenPlaylists) {
                            scheme.onSecondaryContainer
                        } else {
                            scheme.onSurfaceVariant
                        },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = Spacing.md, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (state.showHiddenPlaylists) {
                                Icon(
                                    painter = painterResource(DowntifyIcons.Check),
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                            Text(
                                text = "Hidden",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (state.showHiddenPlaylists) FontWeight.Bold else FontWeight.Medium,
                            )
                        }
                    }
                }
            }
            LibraryTab.Albums, LibraryTab.Artists -> {}
        }
        Spacer(Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
            val sortLabel = stringResource(R.string.library_sort, stringResource(state.sort.label))
            if (state.tab == LibraryTab.Songs) {
                // Songs are always a list: the sort stands alone.
                ToolbarButton(DowntifyIcons.Sort, sortLabel, IconButtonDefaults.shapes()) { sorting = true }
            } else {
                val grid = state.layout == LibraryLayout.Grid
                ToolbarButton(
                    icon = if (grid) DowntifyIcons.ListView else DowntifyIcons.GridView,
                    label = stringResource(if (grid) R.string.library_show_list else R.string.library_show_grid),
                    shapes = IconButtonShapes(
                        ButtonGroupDefaults.connectedLeadingButtonShape,
                        ButtonGroupDefaults.connectedLeadingButtonPressShape,
                    ),
                    onClick = onToggleLayout,
                )
                ToolbarButton(
                    icon = DowntifyIcons.Sort,
                    label = sortLabel,
                    shapes = IconButtonShapes(
                        ButtonGroupDefaults.connectedTrailingButtonShape,
                        ButtonGroupDefaults.connectedTrailingButtonPressShape,
                    ),
                ) { sorting = true }
            }
        }
    }
    if (sorting) {
        SortSheet(
            sort = state.sort,
            descending = state.sortDescending,
            onSort = onSort,
            onDescending = onSortDescending,
            onDismiss = { sorting = false },
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ToolbarButton(icon: Int, label: String, shapes: IconButtonShapes, onClick: () -> Unit) {
    FilledTonalIconButton(onClick = onClick, shapes = shapes, modifier = Modifier.size(TOOLBAR_BUTTON)) {
        Icon(painterResource(icon), contentDescription = label)
    }
}

/**
 * How the library is sorted, after PixelPlayer's sheet: the order (ascending or descending) as one
 * card that flips it, then the sorts as a segmented list of radio rows. It stays open, so both can
 * change; the lists behind it follow at once.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SortSheet(
    sort: LibrarySort,
    descending: Boolean,
    onSort: (LibrarySort) -> Unit,
    onDescending: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = scheme.surfaceContainerHigh) {
        Column(
            Modifier.padding(horizontal = Spacing.screen).padding(bottom = Spacing.xl),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Text(
                stringResource(R.string.library_sort_by),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.padding(start = Spacing.sm, bottom = Spacing.xs).semantics { heading() },
            )
            OrderCard(descending, onToggle = { onDescending(!descending) })
            Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(ListStyle.Segmented.gap)) {
                LibrarySort.entries.forEachIndexed { index, option ->
                    val selected = option == sort
                    val shape = ListStyle.Segmented.shapeOf(index, LibrarySort.entries.size)
                    SegmentedListItem(
                        selected = selected,
                        onClick = { onSort(option) },
                        shapes = ListItemShapes(shape, shape, shape, shape, shape, shape),
                        colors = ListItemDefaults.segmentedColors(
                            containerColor = scheme.surfaceContainerLow,
                            selectedContainerColor = scheme.secondaryContainer,
                        ),
                        trailingContent = { RadioButton(selected = selected, onClick = null) },
                    ) {
                        Text(stringResource(option.label), style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        }
    }
}

/** "Order · Ascending" in primaryContainer: a tap flips it, and the arrow turns half a circle. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun OrderCard(descending: Boolean, onToggle: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val turn by animateFloatAsState(
        if (descending) HALF_TURN else 0f,
        MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "sortOrderArrow",
    )
    Surface(
        onClick = onToggle,
        shape = DowntifyShape.Section,
        color = scheme.primaryContainer,
        contentColor = scheme.onPrimaryContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.padding(Spacing.lg),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.lg),
        ) {
            IconAvatar(
                DowntifyIcons.ArrowUpward,
                modifier = Modifier.rotate(turn),
                container = scheme.onPrimaryContainer.copy(alpha = ORDER_ICON_ALPHA),
                content = scheme.onPrimaryContainer,
                size = 48.dp,
            )
            Column {
                Text(
                    stringResource(R.string.library_sort_order),
                    style = MaterialTheme.typography.labelLarge,
                    color = scheme.onPrimaryContainer.copy(alpha = ORDER_LABEL_ALPHA),
                )
                Text(
                    stringResource(
                        if (descending) R.string.library_sort_descending else R.string.library_sort_ascending,
                    ),
                    style = MaterialTheme.typography.titleLargeEmphasized,
                )
            }
        }
    }
}

/**
 * Album and playlist covers: as many columns as fit [CoverGridMinSize] each, but never fewer than two.
 * `Adaptive(160.dp)` alone gave one huge cover on a 360 dp phone (360 - 2 x 16 padding leaves room for
 * 1.9 columns once the 16 dp gap is counted).
 */
internal class AtLeastTwoColumns(private val minSize: Dp) : GridCells {
    override fun Density.calculateCrossAxisCellSizes(availableSize: Int, spacing: Int): List<Int> {
        val count = ((availableSize + spacing) / (minSize.roundToPx() + spacing)).coerceAtLeast(MIN_COLUMNS)
        val room = availableSize - spacing * (count - 1)
        // Spread the remainder pixels, so the cells add up to the available width exactly.
        return List(count) { room / count + if (it < room % count) 1 else 0 }
    }

    private companion object {
        const val MIN_COLUMNS = 2
    }
}

private val CoverGridMinSize = 160.dp
private val gridCells = AtLeastTwoColumns(CoverGridMinSize)

// The end leaves room for the scrollbar; the bottom clears the mini player and the bar.
private val gridPadding: PaddingValues
    @Composable get() =
        PaddingValues(start = Spacing.screen, end = Spacing.screen, top = Spacing.sm, bottom = Spacing.xl)
            .plusBottomBars()
private val listPadding: PaddingValues
    @Composable get() = gridPadding
private val listGap = Arrangement.spacedBy(ListStyle.Separated.gap)

/** Songs are a long list: closer together, as PixelPlayer's. */
private val songsGap = Arrangement.spacedBy(Spacing.xs)
private val PANEL_CORNER = 32.dp
private val TOOLBAR_BUTTON = 48.dp
private const val TINT_ALPHA = 0.18f
private const val HALF_TURN = 180f
private const val ORDER_ICON_ALPHA = 0.12f
private const val ORDER_LABEL_ALPHA = 0.8f

@Composable
private fun BoxScope.Scrollbar(state: LazyListState) {}

@Composable
private fun BoxScope.Scrollbar(state: LazyGridState) {}

@Composable
private fun Albums(state: LibraryUiState, navigation: LibraryNavigation) {
    val covers = LocalCoverUrls.current
    if (state.albums.isEmpty()) return Empty(R.string.library_empty_albums)
    Box(Modifier.fillMaxSize()) {
        if (state.layout == LibraryLayout.Grid) {
            val grid = rememberLazyGridState()
            LazyVerticalGrid(
                columns = gridCells,
                state = grid,
                contentPadding = gridPadding,
                horizontalArrangement = Arrangement.spacedBy(Spacing.lg),
                verticalArrangement = Arrangement.spacedBy(20.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(state.albums, key = { it.id }) { album ->
                    CoverCard(album.title, albumSubtitle(album), covers.track(album.coverTrackId), {
                        navigation.onAlbum(album.id)
                    })
                }
            }
            Scrollbar(grid)
        } else {
            val list = rememberLazyListState()
            LazyColumn(Modifier.fillMaxSize(), list, contentPadding = listPadding, verticalArrangement = listGap) {
                items(state.albums, key = { it.id }) { album ->
                    CoverItem(
                        album.title,
                        albumSubtitle(album),
                        covers.track(album.coverTrackId, ServerUrls.COVER_SMALL),
                        { navigation.onAlbum(album.id) },
                    )
                }
            }
            Scrollbar(list)
        }
    }
}

@Composable
private fun Artists(state: LibraryUiState, navigation: LibraryNavigation) {
    val covers = LocalCoverUrls.current
    if (state.artists.isEmpty()) return Empty(R.string.library_empty_artists)
    Box(Modifier.fillMaxSize()) {
        if (state.layout == LibraryLayout.Grid) {
            val grid = rememberLazyGridState()
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 104.dp),
                state = grid,
                contentPadding = gridPadding,
                horizontalArrangement = Arrangement.spacedBy(Spacing.lg),
                verticalArrangement = Arrangement.spacedBy(20.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(state.artists, key = { it.id }) { artist ->
                    ArtistCard(
                        name = artist.name,
                        coverUrl = covers.artistPhoto(artist.name),
                        fallbackUrl = covers.track(artist.coverTrackId),
                        onClick = { navigation.onArtist(artist.id) },
                        size = 104.dp,
                    )
                }
            }
            Scrollbar(grid)
        } else {
            val list = rememberLazyListState()
            LazyColumn(Modifier.fillMaxSize(), list, contentPadding = listPadding, verticalArrangement = listGap) {
                items(state.artists, key = { it.id }) { artist ->
                    CoverItem(
                        title = artist.name,
                        subtitle = artistSubtitle(artist),
                        coverUrl = covers.artistPhoto(artist.name),
                        fallbackUrl = covers.track(artist.coverTrackId, ServerUrls.COVER_SMALL),
                        onClick = { navigation.onArtist(artist.id) },
                        round = true,
                        placeholderIcon = DowntifyIcons.Artist,
                    )
                }
            }
            Scrollbar(list)
        }
    }
}

@Composable
private fun Playlists(
    state: LibraryUiState,
    navigation: LibraryNavigation,
    onUnhide: (String) -> Unit = {},
) {
    val covers = LocalCoverUrls.current
    val scheme = MaterialTheme.colorScheme
    val liked = stringResource(R.string.liked_songs)

    fun open(item: PlaylistItem) = item.playlist?.let { navigation.onPlaylist(it.name) } ?: navigation.onLiked()

    @Composable
    fun cover(item: PlaylistItem, size: Int) =
        item.playlist?.let { covers.playlist(it, item.coverTrackId, size) } ?: covers.track(item.coverTrackId, size)

    fun placeholder(item: PlaylistItem) =
        if (item.playlist == null) DowntifyIcons.FavoriteFilled else DowntifyIcons.Playlist

    @Composable
    fun subtitleOf(item: PlaylistItem): String {
        val base = songsCount(item.count)
        val pl = item.playlist ?: return base
        return buildString {
            append(base)
            if (pl.owner.isNotBlank()) append(" · ${pl.owner}")
            if (pl.isPublic) append(" · Public")
        }
    }

    Column(Modifier.fillMaxSize()) {
        if (state.showHiddenPlaylists) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (state.hiddenPlaylists.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        EmptyState(
                            icon = DowntifyIcons.Playlist,
                            title = "No hidden playlists",
                            body = "Playlists you hide will appear here.",
                        )
                    }
                } else {
                    val list = rememberLazyListState()
                    LazyColumn(
                        Modifier.fillMaxSize(),
                        state = list,
                        contentPadding = listPadding,
                        verticalArrangement = listGap,
                    ) {
                        items(state.hiddenPlaylists, key = { it.name }) { hiddenPl ->
                            Surface(
                                onClick = { navigation.onPlaylist(hiddenPl.name) },
                                shape = RoundedCornerShape(16.dp),
                                color = scheme.surfaceContainerHigh,
                                contentColor = scheme.onSurface,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    Modifier.padding(horizontal = Spacing.md, vertical = Spacing.sm),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = hiddenPl.title,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        Text(
                                            text = "${hiddenPl.trackIds.size} songs",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = scheme.onSurfaceVariant,
                                        )
                                    }
                                    TextButton(onClick = { onUnhide(hiddenPl.name) }) {
                                        Text("Unhide")
                                    }
                                }
                            }
                        }
                    }
                    Scrollbar(list)
                }
            }
        } else {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (state.playlists.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        EmptyState(
                            icon = DowntifyIcons.Playlist,
                            title = "No playlists found",
                            body = "Create a new playlist above or add tracks from your library.",
                        )
                    }
                } else if (state.layout == LibraryLayout.Grid) {
                    val grid = rememberLazyGridState()
                    LazyVerticalGrid(
                        columns = gridCells,
                        state = grid,
                        contentPadding = gridPadding,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.lg),
                        verticalArrangement = Arrangement.spacedBy(20.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(state.playlists, key = { it.playlist?.name ?: "__liked__" }) { item ->
                            val pl = item.playlist
                            CoverCard(
                                title = pl?.title ?: liked,
                                subtitle = subtitleOf(item),
                                coverUrl = cover(item, 300),
                                onClick = { open(item) },
                                placeholderIcon = placeholder(item),
                                overlay = if (pl?.blend == true && pl.members.isNotEmpty()) {
                                    {
                                        Row(
                                            modifier = Modifier
                                                .align(Alignment.BottomStart)
                                                .fillMaxWidth()
                                                .padding(8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            UserAvatarStack(
                                                users = pl.members,
                                                size = 24.dp,
                                                maxShown = 4,
                                            )
                                            if (pl.tasteMatch > 0) {
                                                Surface(
                                                    shape = CircleShape,
                                                    color = Color.Black.copy(alpha = 0.72f),
                                                ) {
                                                    Text(
                                                        text = "${pl.tasteMatch}%",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = Color.White,
                                                        modifier = Modifier.padding(
                                                            horizontal = 8.dp,
                                                            vertical = 3.dp,
                                                        ),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                } else {
                                    null
                                },
                            )
                        }
                    }
                    Scrollbar(grid)
                } else {
                    val list = rememberLazyListState()
                    LazyColumn(
                        Modifier.fillMaxSize(),
                        list,
                        contentPadding = listPadding,
                        verticalArrangement = listGap,
                    ) {
                        items(state.playlists, key = { it.playlist?.name ?: "__liked__" }) { item ->
                            val pl = item.playlist
                            CoverItem(
                                title = pl?.title ?: liked,
                                subtitle = subtitleOf(item),
                                coverUrl = cover(item, 150),
                                onClick = { open(item) },
                                placeholderIcon = placeholder(item),
                                trailing = if (pl?.blend == true && pl.members.isNotEmpty()) {
                                    {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            if (pl.tasteMatch > 0) {
                                                Text(
                                                    text = "${pl.tasteMatch}%",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.primary,
                                                )
                                            }
                                            UserAvatarStack(
                                                users = pl.members,
                                                size = 26.dp,
                                                maxShown = 4,
                                            )
                                        }
                                    }
                                } else {
                                    null
                                },
                            )
                        }
                    }
                    Scrollbar(list)
                }
            }
        }
    }
}

@Composable
private fun Songs(state: LibraryUiState, onPlay: (Int) -> Unit, actions: TrackActions) {
    val covers = LocalCoverUrls.current
    if (state.songs.isEmpty()) return Empty(R.string.library_empty_songs)
    Box(Modifier.fillMaxSize()) {
        val list = rememberLazyListState()
        LazyColumn(Modifier.fillMaxSize(), list, contentPadding = listPadding, verticalArrangement = songsGap) {
            itemsIndexed(state.songs, key = { _, track: Track -> track.id }) { index, track ->
                TrackItem(
                    track = track,
                    onClick = { onPlay(index) },
                    coverUrl = covers.track(track.id.takeIf { track.hasCover }, 150),
                    isCurrent = track.id == state.currentTrackId,
                    isPlaying = state.isPlaying,
                    isLiked = track.id in state.likedIds,
                    actions = actions,
                    compact = true,
                )
            }
        }
        Scrollbar(list)
    }
}

@Composable
private fun LibrarySearchResults(
    state: LibraryUiState,
    currentTab: LibraryTab,
    navigation: LibraryNavigation,
    onPlaySong: (Int) -> Unit,
    trackActions: TrackActions,
) {
    val covers = LocalCoverUrls.current
    val scheme = MaterialTheme.colorScheme
    val liked = stringResource(R.string.liked_songs)
    val hasResults = state.playlists.isNotEmpty() ||
        state.songs.isNotEmpty() ||
        state.albums.isNotEmpty() ||
        state.artists.isNotEmpty()

    if (!hasResults) {
        Box(Modifier.fillMaxSize().padding(Spacing.xl), contentAlignment = Alignment.Center) {
            Text(
                "No matching results in library",
                style = MaterialTheme.typography.bodyLarge,
                color = scheme.onSurfaceVariant,
            )
        }
        return
    }

    val orderedTabs = remember(currentTab) {
        listOf(currentTab) + LibraryTab.entries.filter { it != currentTab }
    }

    Box(Modifier.fillMaxSize()) {
        val list = rememberLazyListState()
        LazyColumn(Modifier.fillMaxSize(), list, contentPadding = listPadding, verticalArrangement = listGap) {
            orderedTabs.forEach { tab ->
                when (tab) {
                    LibraryTab.Playlists -> {
                        if (state.playlists.isNotEmpty()) {
                            item(key = "section-playlists-header") {
                                Text(
                                    text = "Playlists (${state.playlists.size})",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = scheme.primary,
                                    modifier = Modifier.padding(horizontal = Spacing.sm, vertical = Spacing.xs),
                                )
                            }
                            items(state.playlists, key = { "pl-${it.playlist?.name ?: "__liked__"}" }) { pl ->
                                val itemPl = pl.playlist
                                CoverItem(
                                    title = itemPl?.title ?: liked,
                                    subtitle = if (itemPl == null) {
                                        songsCount(pl.count)
                                    } else {
                                        buildString {
                                            append(songsCount(pl.count))
                                            if (itemPl.owner.isNotBlank()) append(" · ${itemPl.owner}")
                                            if (itemPl.isPublic) append(" · Public")
                                        }
                                    },
                                    coverUrl = itemPl?.let {
                                        covers.playlist(it, pl.coverTrackId, ServerUrls.COVER_SMALL)
                                    } ?: covers.track(pl.coverTrackId, ServerUrls.COVER_SMALL),
                                    onClick = {
                                        if (itemPl != null) navigation.onPlaylist(itemPl.name)
                                        else navigation.onLiked()
                                    },
                                    placeholderIcon = if (itemPl == null) {
                                        DowntifyIcons.FavoriteFilled
                                    } else {
                                        DowntifyIcons.Playlist
                                    },
                                    trailing = if (itemPl?.blend == true && itemPl.members.isNotEmpty()) {
                                        {
                                            UserAvatarStack(
                                                users = itemPl.members,
                                                size = 24.dp,
                                                maxShown = 4,
                                            )
                                        }
                                    } else {
                                        null
                                    },
                                )
                            }
                        }
                    }

                    LibraryTab.Songs -> {
                        if (state.songs.isNotEmpty()) {
                            item(key = "section-songs-header") {
                                Text(
                                    text = "Songs (${state.songs.size})",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = scheme.primary,
                                    modifier = Modifier.padding(horizontal = Spacing.sm, vertical = Spacing.xs),
                                )
                            }
                            itemsIndexed(state.songs, key = { _, track -> "song-${track.id}" }) { index, track ->
                                TrackItem(
                                    track = track,
                                    onClick = { onPlaySong(index) },
                                    coverUrl = covers.track(track.id.takeIf { track.hasCover }, ServerUrls.COVER_SMALL),
                                    isCurrent = track.id == state.currentTrackId,
                                    isPlaying = state.isPlaying,
                                    isLiked = track.id in state.likedIds,
                                    actions = trackActions,
                                    compact = true,
                                )
                            }
                        }
                    }

                    LibraryTab.Albums -> {
                        if (state.albums.isNotEmpty()) {
                            item(key = "section-albums-header") {
                                Text(
                                    text = "Albums (${state.albums.size})",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = scheme.primary,
                                    modifier = Modifier.padding(horizontal = Spacing.sm, vertical = Spacing.xs),
                                )
                            }
                            items(state.albums, key = { "alb-${it.id}" }) { album ->
                                CoverItem(
                                    title = album.title,
                                    subtitle = albumSubtitle(album),
                                    coverUrl = covers.track(album.coverTrackId, ServerUrls.COVER_SMALL),
                                    onClick = { navigation.onAlbum(album.id) },
                                )
                            }
                        }
                    }

                    LibraryTab.Artists -> {
                        if (state.artists.isNotEmpty()) {
                            item(key = "section-artists-header") {
                                Text(
                                    text = "Artists (${state.artists.size})",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = scheme.primary,
                                    modifier = Modifier.padding(horizontal = Spacing.sm, vertical = Spacing.xs),
                                )
                            }
                            items(state.artists, key = { "art-${it.id}" }) { artist ->
                                CoverItem(
                                    title = artist.name,
                                    subtitle = artistSubtitle(artist),
                                    coverUrl = covers.artistPhoto(artist.name),
                                    fallbackUrl = covers.track(artist.coverTrackId, ServerUrls.COVER_SMALL),
                                    onClick = { navigation.onArtist(artist.id) },
                                    round = true,
                                    placeholderIcon = DowntifyIcons.Artist,
                                )
                            }
                        }
                    }
                }
            }
        }
        Scrollbar(list)
    }
}

@Composable
private fun Empty(title: Int) {
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            EmptyState(
                icon = DowntifyIcons.Library,
                title = stringResource(title),
                body = stringResource(R.string.library_empty_body),
                hero = true,
            )
        }
    }
}

private val LibraryTab.label: Int
    get() = when (this) {
        LibraryTab.Albums -> R.string.library_albums
        LibraryTab.Artists -> R.string.library_artists
        LibraryTab.Playlists -> R.string.library_playlists
        LibraryTab.Songs -> R.string.library_songs
    }

private val LibrarySort.label: Int
    get() = when (this) {
        LibrarySort.RecentlyAdded -> R.string.library_sort_recent
        LibrarySort.Alphabetical -> R.string.library_sort_alpha
        LibrarySort.Artist -> R.string.library_sort_artist
    }

@PhonePreviews
@Composable
private fun LibraryAlbumsPreview() {
    DowntifyTheme {
        LibraryScreen(
            state = LibraryUiState(loading = false, albums = PreviewData.albums),
            navigation = LibraryNavigation(),
            onSelectTab = {},
            onSort = {},
            onToggleLayout = {},
            onRefresh = {},
            onPlaySong = {},
        )
    }
}

@PhonePreviews
@Composable
private fun LibrarySongsPreview() {
    DowntifyTheme {
        LibraryScreen(
            state = LibraryUiState(
                loading = false,
                tab = LibraryTab.Songs,
                songs = PreviewData.tracks,
                currentTrackId = "t2",
            ),
            navigation = LibraryNavigation(),
            onSelectTab = {},
            onSort = {},
            onToggleLayout = {},
            onRefresh = {},
            onPlaySong = {},
            trackActions = TrackActions(onAddToQueue = {}),
        )
    }
}

@PhonePreviews
@Composable
private fun OrderCardPreview() {
    DowntifyTheme {
        Surface {
            OrderCard(descending = false, onToggle = {})
        }
    }
}
