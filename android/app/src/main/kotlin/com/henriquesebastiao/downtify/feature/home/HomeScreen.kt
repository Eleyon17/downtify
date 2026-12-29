package com.henriquesebastiao.downtify.feature.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.henriquesebastiao.downtify.R
import com.henriquesebastiao.downtify.core.designsystem.component.Artwork
import com.henriquesebastiao.downtify.core.designsystem.component.ArtworkTone
import com.henriquesebastiao.downtify.core.designsystem.component.CircleButton
import com.henriquesebastiao.downtify.core.designsystem.component.DowntifyIcons
import com.henriquesebastiao.downtify.core.designsystem.component.EmptyState
import com.henriquesebastiao.downtify.core.designsystem.component.PhonePreviews
import com.henriquesebastiao.downtify.core.designsystem.component.SectionCard
import com.henriquesebastiao.downtify.core.designsystem.component.SectionHeader
import com.henriquesebastiao.downtify.core.designsystem.component.Tag
import com.henriquesebastiao.downtify.core.designsystem.component.TagTone
import com.henriquesebastiao.downtify.core.designsystem.theme.DowntifyShape
import com.henriquesebastiao.downtify.core.designsystem.theme.DowntifyTheme
import com.henriquesebastiao.downtify.core.designsystem.theme.Spacing
import com.henriquesebastiao.downtify.core.model.Album
import com.henriquesebastiao.downtify.core.model.BlendPlaylist
import com.henriquesebastiao.downtify.core.model.PlaybackContextType
import com.henriquesebastiao.downtify.core.model.Playlist
import com.henriquesebastiao.downtify.core.model.RecentContext
import com.henriquesebastiao.downtify.core.model.Track
import com.henriquesebastiao.downtify.core.network.ServerUrls
import com.henriquesebastiao.downtify.feature.invites.BlendStoryDialog
import com.henriquesebastiao.downtify.ui.common.CoverCard
import com.henriquesebastiao.downtify.ui.common.LocalCoverUrls
import com.henriquesebastiao.downtify.ui.common.PreviewData
import com.henriquesebastiao.downtify.ui.common.ProfileSwitcherHost
import com.henriquesebastiao.downtify.ui.common.UserAvatar
import com.henriquesebastiao.downtify.ui.common.UserAvatarStack
import com.henriquesebastiao.downtify.ui.common.albumSubtitle
import com.henriquesebastiao.downtify.ui.common.plusBottomBars
import com.henriquesebastiao.downtify.ui.common.songsCount

@Composable
fun HomeRoute(
    onOpenMenu: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenRecent: (RecentContext) -> Unit,
    onOpenAlbum: (String) -> Unit,
    onSeeAll: () -> Unit,
    onOpenDiscover: () -> Unit,
    onOpenPodcasts: () -> Unit,
    onOpenSimilar: () -> Unit,
    onOpenInvites: () -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    HomeScreen(
        state,
        onOpenSettings,
        onOpenRecent,
        onOpenAlbum,
        onSeeAll,
        viewModel::refresh,
        modifier,
        onOpenDiscover,
        onOpenPodcasts,
        onOpenSimilar,
        onOpenMenu = onOpenMenu,
        onOpenInvites = onOpenInvites,
        onPlaySuggestedMix = { viewModel.playSuggestedMix(null) },
        onPlaySuggestedMixArtist = { artist -> viewModel.playSuggestedMix(artist) },
        onPlayRecentTrack = viewModel::playRecentTrack,
        onPlayPlaylist = viewModel::playPlaylist,
        onPlayBlend = viewModel::playBlend,
        onOpenBlendStory = viewModel::setStoryBlend,
        onOpenBlendPlaylist = { blend ->
            onOpenRecent(
                RecentContext(
                    type = PlaybackContextType.Playlist,
                    refId = blend.playlistName,
                    title = blend.name,
                    coverTrackId = blend.trackIds.firstOrNull(),
                    playedAt = 0,
                ),
            )
        },
        onOpenPlaylist = { pl ->
            onOpenRecent(
                RecentContext(
                    type = if (pl.liked) PlaybackContextType.Liked else PlaybackContextType.Playlist,
                    refId = if (pl.liked) "" else pl.name,
                    title = pl.title,
                    coverTrackId = pl.trackIds.firstOrNull(),
                    playedAt = 0,
                ),
            )
        },
    )
}

@Suppress("LongParameterList")
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun HomeScreen(
    state: HomeUiState,
    onOpenSettings: () -> Unit,
    onOpenRecent: (RecentContext) -> Unit,
    onOpenAlbum: (String) -> Unit,
    onSeeAll: () -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenDiscover: () -> Unit = {},
    onOpenPodcasts: () -> Unit = {},
    onOpenSimilar: () -> Unit = {},
    onOpenMenu: () -> Unit = {},
    onOpenInvites: () -> Unit = {},
    onPlaySuggestedMix: () -> Unit = {},
    onPlaySuggestedMixArtist: (String) -> Unit = {},
    onPlayRecentTrack: (Track) -> Unit = {},
    onPlayPlaylist: (Playlist) -> Unit = {},
    onOpenPlaylist: (Playlist) -> Unit = {},
    onPlayBlend: (BlendPlaylist) -> Unit = {},
    onOpenBlendStory: (BlendPlaylist?) -> Unit = {},
    onOpenBlendPlaylist: (BlendPlaylist) -> Unit = {},
) {
    var showProfileSwitcher by rememberSaveable { mutableStateOf(false) }
    ProfileSwitcherHost(
        open = showProfileSwitcher,
        onDismiss = { showProfileSwitcher = false },
        onOpenInvites = onOpenInvites,
    )
    Scaffold(
        modifier = modifier,
        contentWindowInsets = WindowInsets(0),
        topBar = {
            TopAppBar(
                title = {
                    val profile = state.profile
                    val coverUrls = LocalCoverUrls.current
                    val label = profile?.displayLabel?.takeIf { it.isNotBlank() }
                        ?: stringResource(R.string.app_name)
                    val avatarUrl = if (profile != null) {
                        coverUrls.userAvatar(profile.id, profile.hasAvatar, profile.avatarVersion)
                    } else {
                        null
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(onClick = onOpenInvites)
                            .heightIn(min = 48.dp)
                            .padding(horizontal = Spacing.sm, vertical = Spacing.xs),
                    ) {
                        UserAvatar(
                            avatarUrl = avatarUrl,
                            initial = profile?.initial.orEmpty(),
                            contentDescription = stringResource(R.string.invites_open_settings),
                            size = 34.dp,
                            badgeCount = state.inviteBadgeCount,
                        )
                        Text(
                            text = label,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                actions = {
                    CircleButton(
                        DowntifyIcons.Repeat,
                        stringResource(R.string.profile_switch_action),
                        { showProfileSwitcher = true },
                        Modifier.padding(end = Spacing.xs),
                    )
                    CircleButton(
                        DowntifyIcons.Settings,
                        stringResource(R.string.action_settings),
                        onOpenSettings,
                        Modifier.padding(end = Spacing.sm),
                    )
                },
            )
        },
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = state.refreshing,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            LazyColumn(
                contentPadding = PaddingValues(bottom = Spacing.xl).plusBottomBars(),
                modifier = Modifier.fillMaxSize(),
            ) {
                item(key = "status") {
                    ServerStatusLine(state, Modifier.padding(horizontal = Spacing.screen, vertical = Spacing.sm))
                }
                when {
                    state.loading -> item(key = "loading") {
                        Box(Modifier.fillMaxWidth().padding(Spacing.xxl), contentAlignment = Alignment.Center) {
                            LoadingIndicator()
                        }
                    }

                    state.libraryEmpty -> item(key = "empty") {
                        if (state.favoritePlaylists.isNotEmpty()) HomeAccess(state, onOpenRecent)
                        EmptyState(
                            icon = if (state.isOffline) DowntifyIcons.Offline else DowntifyIcons.Library,
                            title = stringResource(
                                if (state.isOffline) R.string.offline_empty_title else R.string.home_empty_title,
                            ),
                            body = stringResource(
                                if (state.isOffline) R.string.offline_empty_body else R.string.home_empty_body,
                            ),
                            hero = true,
                        )
                    }

                    else -> {
                        if (state.suggestedMix != null && state.suggestedMix.tracks.isNotEmpty()) {
                            item(key = "suggested_mix") {
                                SuggestedMixHeroCard(
                                    mix = state.suggestedMix,
                                    onPlay = onPlaySuggestedMix,
                                    onSelectArtist = onPlaySuggestedMixArtist,
                                    modifier = Modifier.padding(horizontal = Spacing.screen, vertical = Spacing.sm),
                                )
                            }
                        }
                        if (state.blends.isNotEmpty()) {
                            item(key = "made_for_us") {
                                MadeForUsBlendSection(
                                    blends = state.blends,
                                    onPlayBlend = onPlayBlend,
                                    onOpenStory = { onOpenBlendStory(it) },
                                    onOpenPlaylist = onOpenBlendPlaylist,
                                    onOpenInvites = onOpenInvites,
                                )
                            }
                        }
                        if (state.recentTracks.isNotEmpty()) {
                            item(key = "jump_spotlight") {
                                JumpBackInSpotlightSection(
                                    tracks = state.recentTracks,
                                    playingTrackId = state.playingTrackId,
                                    isPlaying = state.isPlaying,
                                    onPlayTrack = onPlayRecentTrack,
                                    onOpenAlbum = onOpenAlbum,
                                )
                            }
                        } else if (state.jumpBackIn.isNotEmpty()) {
                            item(key = "access") { HomeAccess(state, onOpenRecent) }
                        }
                        if (state.playlists.isNotEmpty()) {
                            item(key = "playlists") {
                                YourPlaylistsSection(
                                    playlists = state.playlists,
                                    onOpenPlaylist = onOpenPlaylist,
                                    onPlayPlaylist = onPlayPlaylist,
                                    onSeeAll = onSeeAll,
                                )
                            }
                        }
                        if (state.recentlyAdded.isNotEmpty()) {
                            item(key = "recent") { RecentlyAdded(state.recentlyAdded, onOpenAlbum, onSeeAll) }
                        }
                    }
                }
                if (!state.loading) {
                    item(key = "shortcuts") {
                        Shortcuts(
                            showDiscover = state.showDiscover && !state.libraryEmpty,
                            showPodcasts = state.showPodcasts,
                            onOpenDiscover = onOpenDiscover,
                            onOpenPodcasts = onOpenPodcasts,
                            onOpenSimilar = onOpenSimilar,
                        )
                    }
                }
            }
        }
    }

    state.storyBlend?.let { story ->
        BlendStoryDialog(
            blend = story,
            onDismiss = { onOpenBlendStory(null) },
            onOpenPlaylist = { onOpenBlendPlaylist(story) },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MadeForUsBlendSection(
    blends: List<BlendPlaylist>,
    onPlayBlend: (BlendPlaylist) -> Unit,
    onOpenStory: (BlendPlaylist) -> Unit,
    onOpenPlaylist: (BlendPlaylist) -> Unit,
    onOpenInvites: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier = Modifier.padding(top = Spacing.md)) {
        SectionHeader(
            title = stringResource(R.string.blend_home_hub_title),
            actionLabel = stringResource(R.string.invites_title),
            onAction = onOpenInvites,
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = Spacing.screen, vertical = Spacing.xs),
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            items(blends, key = { it.id }) { blend ->
                val count = if (blend.memberCount > 0) blend.memberCount else blend.members.size
                val badge = if (count <= 2) {
                    stringResource(R.string.blend_made_for_two_badge)
                } else {
                    stringResource(R.string.blend_group_badge, count)
                }
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = scheme.surfaceContainer,
                    border = BorderStroke(1.dp, scheme.outlineVariant),
                    modifier = Modifier
                        .width(284.dp)
                        .clickable { onOpenPlaylist(blend) },
                ) {
                    Column(
                        modifier = Modifier.padding(Spacing.lg),
                        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            UserAvatarStack(users = blend.members, size = 34.dp, maxShown = 4)
                            Tag(
                                label = stringResource(
                                    R.string.blend_taste_match_pct,
                                    blend.effectiveTasteMatch(),
                                ),
                                tone = TagTone.Primary,
                                small = true,
                            )
                        }
                        Text(
                            text = badge.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = scheme.primary,
                        )
                        Text(
                            text = blend.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = listOf(
                                blend.memberNamesLabel,
                                songsCount(blend.trackCount),
                            ).filter { it.isNotBlank() }.joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                            verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                        ) {
                            Button(onClick = { onPlayBlend(blend) }) {
                                Text(stringResource(R.string.blend_play_now))
                            }
                            OutlinedButton(onClick = { onOpenStory(blend) }) {
                                Text(stringResource(R.string.blend_taste_match_heading))
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * The server's state: color, icon and words, as every status is shown. A line that wraps, not a
 * tag: "another server answers here" says what to do about it, and that must not be cut off.
 */
@Composable
private fun ServerStatusLine(state: HomeUiState, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val (icon, tint, text) = when (state.status) {
        ServerStatus.Streaming ->
            Triple(DowntifyIcons.Cloud, scheme.primary, stringResource(R.string.home_streaming_from, state.serverName))

        ServerStatus.Syncing ->
            Triple(DowntifyIcons.Refresh, scheme.primary, stringResource(R.string.home_syncing, state.serverName))

        ServerStatus.Unreachable ->
            Triple(DowntifyIcons.Offline, scheme.outline, stringResource(R.string.home_unreachable, state.serverName))

        ServerStatus.DifferentServer ->
            Triple(DowntifyIcons.Warning, scheme.error, stringResource(R.string.home_different_server))
    }
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Icon(painterResource(icon), contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge, color = scheme.onSurfaceVariant)
    }
}

/** Where Discover, Podcasts and Similar live: the tabs stay as designed. */
@Composable
private fun Shortcuts(
    showDiscover: Boolean,
    showPodcasts: Boolean,
    onOpenDiscover: () -> Unit,
    onOpenPodcasts: () -> Unit,
    onOpenSimilar: () -> Unit,
) {
    Column(
        Modifier.padding(horizontal = Spacing.screen).padding(top = Spacing.xl),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        if (showDiscover) {
            Shortcut(
                icon = DowntifyIcons.Explore,
                title = stringResource(R.string.home_shortcut_discover),
                body = stringResource(R.string.home_shortcut_discover_body),
                onClick = onOpenDiscover,
            )
        }
        Shortcut(
            icon = DowntifyIcons.Graphic,
            title = stringResource(R.string.home_shortcut_similar),
            body = stringResource(R.string.home_shortcut_similar_body),
            onClick = onOpenSimilar,
        )
        if (showPodcasts) {
            Shortcut(
                icon = DowntifyIcons.Podcasts,
                title = stringResource(R.string.home_shortcut_podcasts),
                body = stringResource(R.string.home_shortcut_podcasts_body),
                onClick = onOpenPodcasts,
            )
        }
    }
}

@Composable
private fun Shortcut(icon: Int, title: String, body: String, onClick: () -> Unit) {
    SectionCard(
        icon = icon,
        title = title,
        onClick = onClick,
        trailing = {
            Icon(
                painterResource(DowntifyIcons.ChevronRight),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun HomeAccess(state: HomeUiState, onOpen: (RecentContext) -> Unit) {
    val favorites = state.favoritePlaylists.map { playlist ->
        RecentContext(PlaybackContextType.Playlist, playlist.name, playlist.title, playlist.trackIds.firstOrNull(), 0)
    }
    val playlists = state.favoritePlaylists.associateBy { it.name }
    BoxWithConstraints {
        val columns = if (maxWidth >= 480.dp) 3 else 2
        val recentTitle = stringResource(R.string.home_jump_back_in)
        val favoriteTitle = stringResource(R.string.favorite_playlists)
        if (maxWidth >= 840.dp && state.jumpBackIn.isNotEmpty() && favorites.isNotEmpty()) {
            Row(Modifier.fillMaxWidth()) {
                QuickAccessSection(recentTitle, state.jumpBackIn, playlists, columns, onOpen, Modifier.weight(1f))
                QuickAccessSection(favoriteTitle, favorites, playlists, columns, onOpen, Modifier.weight(1f))
            }
        } else {
            Column {
                if (state.jumpBackIn.isNotEmpty()) {
                    QuickAccessSection(recentTitle, state.jumpBackIn, playlists, columns, onOpen)
                }
                if (favorites.isNotEmpty()) QuickAccessSection(favoriteTitle, favorites, playlists, columns, onOpen)
            }
        }
    }
}

@Composable
private fun QuickAccessSection(
    title: String,
    entries: List<RecentContext>,
    playlists: Map<String, Playlist>,
    columns: Int,
    onOpen: (RecentContext) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Column(
        modifier.padding(horizontal = Spacing.screen, vertical = Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f).semantics {
                    heading()
                },
            )
            TextButton(onClick = { expanded = true }) { Text(stringResource(R.string.home_see_all)) }
        }
        entries.take(6).chunked(columns).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                row.forEach { entry -> QuickAccessTile(entry, playlists, onOpen, Modifier.weight(1f)) }
                repeat(columns - row.size) { Box(Modifier.weight(1f)) }
            }
        }
    }
    if (expanded) {
        AlertDialog(
            onDismissRequest = { expanded = false },
            title = { Text(title) },
            text = {
                LazyColumn(
                    Modifier.heightIn(max = 480.dp),
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                ) {
                    items(entries) { entry ->
                        QuickAccessTile(entry, playlists, {
                            expanded = false
                            onOpen(it)
                        }, Modifier.fillMaxWidth())
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { expanded = false }) { Text(stringResource(R.string.action_close)) }
            },
        )
    }
}

/** A recent album, artist or playlist as a 64 dp tile: its cover in a squircle, its name on two lines. */
@Composable
private fun QuickAccessTile(
    entry: RecentContext,
    playlists: Map<String, Playlist>,
    onOpen: (RecentContext) -> Unit,
    modifier: Modifier = Modifier,
) {
    val covers = LocalCoverUrls.current
    val playlist = if (entry.type == PlaybackContextType.Playlist) playlists[entry.refId] else null
    val title = if (entry.type == PlaybackContextType.Liked) stringResource(R.string.liked_songs) else entry.title
    Surface(
        onClick = { onOpen(entry) },
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = MaterialTheme.shapes.large,
        modifier = modifier.height(64.dp),
    ) {
        Row(
            Modifier.padding(start = Spacing.sm, end = Spacing.md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Artwork(
                url = when {
                    playlist != null -> covers.playlist(playlist, playlist.trackIds.firstOrNull())
                    entry.type == PlaybackContextType.Artist ->
                        covers.artistPhoto(entry.title) ?: covers.track(entry.coverTrackId, ServerUrls.COVER_SMALL)
                    else -> covers.track(entry.coverTrackId, ServerUrls.COVER_SMALL)
                },
                contentDescription = null,
                shape = if (entry.type == PlaybackContextType.Artist) CircleShape else DowntifyShape.ArtworkThumb,
                placeholderIcon = when (entry.type) {
                    PlaybackContextType.Liked -> DowntifyIcons.FavoriteFilled
                    PlaybackContextType.Artist -> DowntifyIcons.Artist
                    PlaybackContextType.Playlist -> DowntifyIcons.Playlist
                    else -> DowntifyIcons.Album
                },
                tone = if (entry.type == PlaybackContextType.Liked) ArtworkTone.Primary else ArtworkTone.Neutral,
                modifier = Modifier.size(48.dp),
            )
            Text(
                title,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun SuggestedMixHeroCard(
    mix: SuggestedMixUi,
    onPlay: () -> Unit,
    onSelectArtist: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val covers = LocalCoverUrls.current
    val scheme = MaterialTheme.colorScheme
    var selectedArtist by rememberSaveable { mutableStateOf<String?>(null) }
    val artists = mix.topArtists.take(5)
    val orderedIndices = listOf(2, 1, 0, 3, 4).filter { it in artists.indices }
    Surface(
        color = scheme.surfaceContainerHigh,
        shape = RoundedCornerShape(24.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            Modifier.padding(Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            if (orderedIndices.isNotEmpty()) {
                Column(
                    Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        orderedIndices.forEach { idx ->
                            val artist = artists[idx]
                            val orbSize = when (idx) {
                                0 -> 84.dp
                                1, 3 -> 64.dp
                                else -> 50.dp
                            }
                            Surface(
                                onClick = {
                                    selectedArtist = artist.name
                                    onSelectArtist(artist.name)
                                },
                                shape = CircleShape,
                                color = scheme.surfaceContainerHighest,
                                modifier = Modifier.size(orbSize),
                            ) {
                                Artwork(
                                    url = covers.artistPhoto(artist.name),
                                    fallbackUrl = covers.track(artist.coverTrackId, ServerUrls.COVER_MEDIUM),
                                    contentDescription = artist.name,
                                    shape = CircleShape,
                                    placeholderIcon = DowntifyIcons.Artist,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                    }
                    val activeName = selectedArtist ?: artists.firstOrNull()?.name.orEmpty()
                    if (activeName.isNotBlank()) {
                        Surface(
                            color = scheme.secondaryContainer,
                            shape = CircleShape,
                        ) {
                            Text(
                                text = activeName,
                                style = MaterialTheme.typography.labelMedium,
                                color = scheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = Spacing.md, vertical = 4.dp),
                            )
                        }
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                Column(
                    Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "DAILY MIX · ${mix.tracks.size} SONGS",
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.primary,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = mix.title,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    if (mix.subtitle.isNotBlank()) {
                        Text(
                            text = mix.subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Button(onClick = onPlay) {
                    Icon(
                        painterResource(DowntifyIcons.Play),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = "Play",
                        modifier = Modifier.padding(start = Spacing.xs),
                    )
                }
            }
        }
    }
}

@Composable
private fun JumpBackInSpotlightSection(
    tracks: List<Track>,
    playingTrackId: String?,
    isPlaying: Boolean,
    onPlayTrack: (Track) -> Unit,
    onOpenAlbum: (String) -> Unit,
) {
    val spotlight = tracks.firstOrNull() ?: return
    val distinctAll = tracks.distinctBy { it.id }
    val desktopRail = distinctAll.drop(1).take(4)
    val mobileStrip = distinctAll.take(15)
    var showAllRecent by rememberSaveable { mutableStateOf(false) }
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .padding(vertical = Spacing.md),
    ) {
        val wide = maxWidth >= 800.dp
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.screen),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    if (wide) stringResource(R.string.home_jump_back_in) else "Recently played",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.semantics { heading() },
                )
                if (!wide) {
                    TextButton(onClick = { showAllRecent = true }) {
                        Text("Show all", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
            if (wide) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.screen),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    JumpSpotlightCard(
                        track = spotlight,
                        isPlaying = isPlaying && playingTrackId == spotlight.id,
                        onPlay = { onPlayTrack(spotlight) },
                        onOpenAlbum = onOpenAlbum,
                        modifier = Modifier.weight(1.15f),
                    )
                    if (desktopRail.isNotEmpty()) {
                        RecentlyPlayedRail(
                            tracks = desktopRail,
                            playingTrackId = playingTrackId,
                            isPlaying = isPlaying,
                            onPlayTrack = onPlayTrack,
                            onShowAll = { showAllRecent = true },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            } else {
                RecentlyPlayedStrip(
                    tracks = mobileStrip,
                    playingTrackId = playingTrackId,
                    isPlaying = isPlaying,
                    onPlayTrack = onPlayTrack,
                )
            }
        }
    }
    if (showAllRecent) {
        RecentlyPlayedAllDialog(
            tracks = tracks.take(100),
            playingTrackId = playingTrackId,
            isPlaying = isPlaying,
            onPlayTrack = onPlayTrack,
            onDismiss = { showAllRecent = false },
        )
    }
}

@Composable
private fun JumpSpotlightCard(
    track: Track,
    isPlaying: Boolean,
    onPlay: () -> Unit,
    onOpenAlbum: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val covers = LocalCoverUrls.current
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = scheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.6f)),
        modifier = modifier,
    ) {
        Box(
            Modifier.background(
                Brush.linearGradient(
                    listOf(
                        scheme.primaryContainer.copy(alpha = 0.35f),
                        scheme.surfaceContainerHigh,
                    ),
                ),
            ),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(148.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .clickable(onClick = onPlay),
                    contentAlignment = Alignment.Center,
                ) {
                    Artwork(
                        url = covers.track(track.id.takeIf { track.hasCover }, ServerUrls.COVER_MEDIUM),
                        contentDescription = track.displayTitle,
                        shape = RoundedCornerShape(18.dp),
                        placeholderIcon = DowntifyIcons.Song,
                        modifier = Modifier.fillMaxSize(),
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(Spacing.xs)
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.62f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painterResource(if (isPlaying) DowntifyIcons.Pause else DowntifyIcons.Play),
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                Column(
                    Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Surface(
                        shape = CircleShape,
                        color = if (isPlaying) scheme.primaryContainer else scheme.surfaceContainerHighest,
                    ) {
                        Text(
                            text = if (isPlaying) "Playing" else "Just Played",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isPlaying) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                    Text(
                        text = track.displayTitle,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = listOf(track.displayArtist, track.album).filter { it.isNotBlank() }.joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (track.albumId.isNotBlank()) {
                        Surface(
                            onClick = { onOpenAlbum(track.albumId) },
                            shape = CircleShape,
                            color = scheme.surfaceContainerHighest,
                            border = BorderStroke(1.dp, scheme.outlineVariant),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = Spacing.md, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = "Album",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Icon(
                                    painterResource(DowntifyIcons.OpenInNew),
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp),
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
private fun RecentlyPlayedStrip(
    tracks: List<Track>,
    playingTrackId: String?,
    isPlaying: Boolean,
    onPlayTrack: (Track) -> Unit,
) {
    val covers = LocalCoverUrls.current
    val scheme = MaterialTheme.colorScheme
    val listState = rememberLazyListState()
    LaunchedEffect(tracks.firstOrNull()?.id) {
        if (tracks.isNotEmpty()) {
            listState.scrollToItem(0)
        }
    }
    LazyRow(
        state = listState,
        contentPadding = PaddingValues(horizontal = Spacing.screen),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        itemsIndexed(tracks, key = { _, it -> it.id }) { idx, track ->
            val active = playingTrackId == track.id
            Column(
                modifier = Modifier
                    .width(120.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onPlayTrack(track) }
                    .padding(bottom = 2.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    border = if (active || idx == 0) {
                        BorderStroke(1.5.dp, scheme.primary.copy(alpha = 0.65f))
                    } else {
                        null
                    },
                    modifier = Modifier.size(120.dp),
                ) {
                    Box(Modifier.fillMaxSize()) {
                        Artwork(
                            url = covers.track(track.id.takeIf { track.hasCover }, ServerUrls.COVER_MEDIUM),
                            contentDescription = track.displayTitle,
                            shape = RoundedCornerShape(16.dp),
                            placeholderIcon = DowntifyIcons.Song,
                            modifier = Modifier.fillMaxSize(),
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(7.dp)
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(
                                    if (active) scheme.primary else Color.Black.copy(alpha = 0.65f),
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                painterResource(
                                    if (active && isPlaying) DowntifyIcons.Pause else DowntifyIcons.Play,
                                ),
                                contentDescription = null,
                                tint = if (active) scheme.onPrimary else Color.White,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
                Text(
                    text = track.displayTitle,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = if (active) scheme.primary else scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = track.displayArtist,
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun RecentlyPlayedRail(
    tracks: List<Track>,
    playingTrackId: String?,
    isPlaying: Boolean,
    onPlayTrack: (Track) -> Unit,
    onShowAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val covers = LocalCoverUrls.current
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = scheme.surfaceContainerLow,
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = modifier,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "RECENTLY PLAYED",
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    fontWeight = FontWeight.SemiBold,
                )
                TextButton(onClick = onShowAll) {
                    Text("Show all", style = MaterialTheme.typography.labelMedium)
                }
            }
            tracks.forEach { track ->
                val active = playingTrackId == track.id
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onPlayTrack(track) }
                        .padding(vertical = 6.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                ) {
                    Artwork(
                        url = covers.track(track.id.takeIf { track.hasCover }, ServerUrls.COVER_SMALL),
                        contentDescription = null,
                        shape = RoundedCornerShape(10.dp),
                        placeholderIcon = DowntifyIcons.Song,
                        modifier = Modifier.size(44.dp),
                    )
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = track.displayTitle,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (active) scheme.primary else scheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = track.displayArtist,
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Icon(
                        painterResource(
                            if (active && isPlaying) DowntifyIcons.Graphic else DowntifyIcons.Play,
                        ),
                        contentDescription = null,
                        tint = if (active) scheme.primary else scheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun RecentlyPlayedAllDialog(
    tracks: List<Track>,
    playingTrackId: String?,
    isPlaying: Boolean,
    onPlayTrack: (Track) -> Unit,
    onDismiss: () -> Unit,
) {
    val covers = LocalCoverUrls.current
    val scheme = MaterialTheme.colorScheme
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = Spacing.md, vertical = Spacing.xl),
            shape = RoundedCornerShape(24.dp),
            color = scheme.surface,
            tonalElevation = 6.dp,
        ) {
            Column(Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = Spacing.lg, end = Spacing.sm, top = Spacing.md, bottom = Spacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "Recently played",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "Last ${tracks.size} songs played · most recent first",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                    TextButton(onClick = onDismiss) {
                        Text("Close")
                    }
                }
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = Spacing.md, vertical = Spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    itemsIndexed(tracks, key = { idx, t -> "${t.id}-$idx" }) { idx, track ->
                        val active = playingTrackId == track.id
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onPlayTrack(track) }
                                .padding(horizontal = Spacing.sm, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                        ) {
                            Text(
                                text = "${idx + 1}",
                                style = MaterialTheme.typography.labelSmall,
                                color = scheme.onSurfaceVariant,
                                modifier = Modifier.width(24.dp),
                            )
                            Artwork(
                                url = covers.track(track.id.takeIf { track.hasCover }, ServerUrls.COVER_SMALL),
                                contentDescription = null,
                                shape = RoundedCornerShape(10.dp),
                                placeholderIcon = DowntifyIcons.Song,
                                modifier = Modifier.size(44.dp),
                            )
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = track.displayTitle,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (active) scheme.primary else scheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = listOf(track.displayArtist, track.album)
                                        .filter { it.isNotBlank() }
                                        .joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = scheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Icon(
                                painterResource(
                                    if (active && isPlaying) DowntifyIcons.Pause else DowntifyIcons.Play,
                                ),
                                contentDescription = null,
                                tint = if (active) scheme.primary else scheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun YourPlaylistsSection(
    playlists: List<Playlist>,
    onOpenPlaylist: (Playlist) -> Unit,
    onPlayPlaylist: (Playlist) -> Unit,
    onSeeAll: () -> Unit,
) {
    val covers = LocalCoverUrls.current
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.padding(top = Spacing.md), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        SectionHeader(
            title = "Your playlists",
            actionLabel = stringResource(R.string.home_see_all),
            onAction = onSeeAll,
        )
        Column(
            Modifier.padding(horizontal = Spacing.screen),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            playlists.forEach { playlist ->
                Surface(
                    onClick = { onOpenPlaylist(playlist) },
                    shape = RoundedCornerShape(18.dp),
                    color = scheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Box(
                        Modifier.background(
                            Brush.horizontalGradient(
                                listOf(
                                    if (playlist.liked) {
                                        scheme.tertiaryContainer.copy(alpha = 0.35f)
                                    } else {
                                        scheme.secondaryContainer.copy(alpha = 0.28f)
                                    },
                                    scheme.surfaceContainerHigh,
                                ),
                            ),
                        ),
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(Spacing.sm),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                        ) {
                            Artwork(
                                url = if (playlist.liked) {
                                    null
                                } else {
                                    covers.playlist(playlist, playlist.trackIds.firstOrNull(), ServerUrls.COVER_SMALL)
                                },
                                contentDescription = null,
                                shape = RoundedCornerShape(12.dp),
                                placeholderIcon = if (playlist.liked) {
                                    DowntifyIcons.FavoriteFilled
                                } else {
                                    DowntifyIcons.Playlist
                                },
                                tone = if (playlist.liked) ArtworkTone.Tertiary else ArtworkTone.Secondary,
                                modifier = Modifier.size(60.dp),
                            )
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = when {
                                            playlist.liked -> "LIKED"
                                            playlist.blend -> if (playlist.tasteMatch > 0) {
                                                "BLEND · ${playlist.tasteMatch}% MATCH"
                                            } else {
                                                "BLEND"
                                            }
                                            playlist.monitored -> "MONITORED"
                                            else -> "PLAYLIST"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (playlist.liked) scheme.tertiary else scheme.primary,
                                    )
                                }
                                Text(
                                    text = if (playlist.liked) stringResource(R.string.liked_songs) else playlist.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    if (playlist.blend && playlist.members.isNotEmpty()) {
                                        UserAvatarStack(
                                            users = playlist.members,
                                            size = 22.dp,
                                            maxShown = 4,
                                        )
                                    }
                                    Text(
                                        text = "${playlist.trackIds.size} tracks",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = scheme.onSurfaceVariant,
                                    )
                                }
                            }
                            CircleButton(
                                icon = DowntifyIcons.Play,
                                contentDescription = playlist.title,
                                onClick = { onPlayPlaylist(playlist) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecentlyAdded(albums: List<Album>, onOpenAlbum: (String) -> Unit, onSeeAll: () -> Unit) {
    val covers = LocalCoverUrls.current
    Column(Modifier.padding(top = Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        SectionHeader(
            stringResource(R.string.home_recently_added),
            actionLabel = stringResource(R.string.home_see_all),
            onAction = onSeeAll,
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = Spacing.screen),
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            items(albums, key = { it.id }) { album ->
                CoverCard(
                    title = album.title,
                    subtitle = albumSubtitle(album),
                    coverUrl = covers.track(album.coverTrackId),
                    onClick = { onOpenAlbum(album.id) },
                    shape = DowntifyShape.Artwork,
                    modifier = Modifier.width(172.dp),
                )
            }
        }
    }
}

private val previewState = HomeUiState(
    loading = false,
    serverName = "nas.local",
    jumpBackIn = listOf(RecentContext(PlaybackContextType.Liked, "", "", null, 0)) +
        PreviewData.albums.map { RecentContext(PlaybackContextType.Album, it.id, it.title, null, 0) },
    recentlyAdded = PreviewData.albums,
    showDiscover = true,
    showPodcasts = true,
)

@PhonePreviews
@Composable
private fun HomePreview() {
    DowntifyTheme {
        HomeScreen(
            state = previewState,
            onOpenSettings = {},
            onOpenRecent = {},
            onOpenAlbum = {},
            onSeeAll = {},
            onRefresh = {},
        )
    }
}

@PhonePreviews
@Composable
private fun HomeEmptyPreview() {
    DowntifyTheme {
        HomeScreen(
            state = HomeUiState(loading = false, serverName = "nas.local", libraryEmpty = true),
            onOpenSettings = {},
            onOpenRecent = {},
            onOpenAlbum = {},
            onSeeAll = {},
            onRefresh = {},
        )
    }
}
