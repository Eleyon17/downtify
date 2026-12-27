package com.henriquesebastiao.downtify.feature.library

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.henriquesebastiao.downtify.core.data.library.LibraryRepository
import com.henriquesebastiao.downtify.core.data.library.LibrarySnapshot
import com.henriquesebastiao.downtify.core.data.library.SyncStatus
import com.henriquesebastiao.downtify.core.data.offline.OfflineRepository
import com.henriquesebastiao.downtify.core.data.session.ServerRepository
import com.henriquesebastiao.downtify.core.data.settings.LibraryLayout
import com.henriquesebastiao.downtify.core.data.settings.LibrarySort
import com.henriquesebastiao.downtify.core.data.settings.SettingsRepository
import com.henriquesebastiao.downtify.core.data.sync.SyncCoordinator
import com.henriquesebastiao.downtify.core.model.Album
import com.henriquesebastiao.downtify.core.model.Artist
import com.henriquesebastiao.downtify.core.model.PlaybackContext
import com.henriquesebastiao.downtify.core.model.PlaybackContextType
import com.henriquesebastiao.downtify.core.model.Playlist
import com.henriquesebastiao.downtify.core.model.Track
import com.henriquesebastiao.downtify.core.player.PlayerController
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class LibraryTab { Playlists, Songs, Albums, Artists }

/** A playlist row: [playlist] null is "Liked songs". [tracks] are the ones in the library, in order. */
data class PlaylistItem(
    val playlist: Playlist?,
    val title: String,
    val count: Int,
    val coverTrackId: String?,
    val tracks: List<Track> = emptyList(),
)

data class LibraryUiState(
    val loading: Boolean = true,
    val tab: LibraryTab = LibraryTab.Playlists,
    val layout: LibraryLayout = LibraryLayout.Grid,
    val sort: LibrarySort = LibrarySort.RecentlyAdded,
    val sortDescending: Boolean = sort.descendingByDefault,
    val albums: List<Album> = emptyList(),
    val artists: List<Artist> = emptyList(),
    val playlists: List<PlaylistItem> = emptyList(),
    val hiddenPlaylists: List<Playlist> = emptyList(),
    val showHiddenPlaylists: Boolean = false,
    val songs: List<Track> = emptyList(),
    val refreshing: Boolean = false,
    val currentTrackId: String? = null,
    val isPlaying: Boolean = false,
    val likedIds: Set<String> = emptySet(),
    val isOffline: Boolean = false,
) {
    /** Whether the tab has anything for Shuffle to play. */
    val canShuffle: Boolean get() = shuffleCandidates(this).isNotEmpty()
}

/** What Shuffle plays: [tracks], shuffled, as [context]. */
data class ShufflePick(val tracks: List<Track>, val context: PlaybackContext)

/**
 * Shuffle on each tab, as in PixelPlayer: on Songs every song; on the others one album, artist or
 * playlist (Liked songs among them) picked at random, its songs shuffled. The context is the one
 * its own page plays with, so that page marks what's playing.
 */
fun shufflePick(state: LibraryUiState, random: Random = Random): ShufflePick? =
    shuffleCandidates(state).randomOrNull(random)

private fun shuffleCandidates(state: LibraryUiState): List<ShufflePick> = when (state.tab) {
    LibraryTab.Songs -> listOf(ShufflePick(state.songs, PlaybackContext(PlaybackContextType.Songs, "", "")))

    LibraryTab.Albums -> state.albums.map {
        ShufflePick(it.tracks, PlaybackContext(PlaybackContextType.Album, it.id, it.title))
    }

    LibraryTab.Artists -> state.artists.map {
        ShufflePick(it.tracks, PlaybackContext(PlaybackContextType.Artist, it.id, it.name))
    }

    LibraryTab.Playlists -> state.playlists.map { item ->
        val context = item.playlist?.let { PlaybackContext(PlaybackContextType.Playlist, it.name, it.title) }
            ?: PlaybackContext(PlaybackContextType.Liked, "", "")
        ShufflePick(item.tracks, context)
    }
}.filter { it.tracks.isNotEmpty() }

@HiltViewModel
class LibraryViewModel @Inject constructor(
    private val library: LibraryRepository,
    private val settings: SettingsRepository,
    private val sync: SyncCoordinator,
    private val player: PlayerController,
    private val savedState: SavedStateHandle,
    private val offline: OfflineRepository,
    private val server: ServerRepository,
) : ViewModel() {

    private val tab = savedState.getStateFlow(KEY_TAB, LibraryTab.Playlists.name)
    private val showHidden = MutableStateFlow(false)
    private val hiddenList = MutableStateFlow<List<Playlist>>(emptyList())

    private val downloadedIdsFlow = offline.state
        .map { it?.files?.keys.orEmpty() }
        .distinctUntilChanged()

    private val effectiveLibrary = combine(
        library.library,
        server.isOffline,
        downloadedIdsFlow,
    ) { snapshot, isOffline, downloadedIds ->
        val filtered = if (snapshot != null && isOffline) {
            LibrarySnapshot(snapshot.tracks.filter { it.id in downloadedIds })
        } else {
            snapshot
        }
        filtered to isOffline
    }

    /** Only the catalog, offline state, and sort order can change these sorted lists. */
    private val sorted = combine(
        effectiveLibrary,
        settings.settings.map { it.librarySort to it.librarySortDescending }.distinctUntilChanged(),
    ) { (snapshot, isOffline), (sort, descending) ->
        Triple(
            snapshot,
            isOffline,
            LibraryUiState(
                loading = snapshot == null,
                sort = sort,
                sortDescending = descending,
                albums = snapshot?.albums.orEmpty().sortedWith(albumOrder(sort, descending)),
                artists = snapshot?.artists.orEmpty().sortedWith(artistOrder(sort, descending)),
                songs = snapshot?.tracks.orEmpty().sortedWith(songOrder(sort, descending)),
                isOffline = isOffline,
            ),
        )
    }.flowOn(Dispatchers.Default)

    private val content = combine(
        sorted,
        library.playlists,
        library.likedIds,
        settings.settings.map { it.libraryLayout }.distinctUntilChanged(),
        combine(showHidden, hiddenList, ::Pair),
    ) { (snapshot, isOffline, lists), playlists, liked, layout, (showingHidden, hidden) ->
        lists.copy(
            layout = layout,
            playlists = playlistItems(snapshot, playlists, liked, isOffline),
            hiddenPlaylists = if (isOffline) emptyList() else hidden,
            showHiddenPlaylists = !isOffline && showingHidden,
            likedIds = liked.toSet(),
        )
    }.flowOn(Dispatchers.Default)

    val uiState: StateFlow<LibraryUiState> = combine(
        content,
        tab,
        library.syncStatus,
        player.nowPlaying,
    ) { content, tabName, syncStatus, playing ->
        content.copy(
            tab = LibraryTab.entries.firstOrNull { it.name == tabName } ?: LibraryTab.Playlists,
            refreshing = syncStatus == SyncStatus.Syncing,
            currentTrackId = playing.trackId,
            isPlaying = playing.isPlaying,
        )
    }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), LibraryUiState())

    fun selectTab(value: LibraryTab) {
        savedState[KEY_TAB] = value.name
    }

    fun setSort(value: LibrarySort) {
        viewModelScope.launch { settings.setLibrarySort(value) }
    }

    fun setSortDescending(value: Boolean) {
        viewModelScope.launch { settings.setLibrarySortDescending(value) }
    }

    fun toggleLayout() {
        val next = if (uiState.value.layout == LibraryLayout.Grid) LibraryLayout.List else LibraryLayout.Grid
        viewModelScope.launch { settings.setLibraryLayout(next) }
    }

    fun refresh() = sync.requestSync(refresh = true)

    fun playSong(index: Int) {
        player.play(uiState.value.songs, index, PlaybackContext(PlaybackContextType.Songs, "", ""))
    }

    fun shuffle() {
        val pick = shufflePick(uiState.value) ?: return
        player.play(pick.tracks, 0, pick.context, shuffle = true)
    }

    fun addToQueue(track: Track) = player.addToQueue(track)

    fun toggleLike(track: Track) {
        viewModelScope.launch { library.setLiked(track.id, track.id !in uiState.value.likedIds) }
    }

    fun toggleShowHiddenPlaylists() {
        val next = !showHidden.value
        showHidden.value = next
        if (next) {
            viewModelScope.launch {
                hiddenList.value = library.fetchAllPlaylistsIncludingHidden().filter { it.hidden }
            }
        }
    }

    fun createPlaylist(name: String, isPublic: Boolean) {
        viewModelScope.launch {
            library.createPlaylist(name, isPublic)
        }
    }

    fun unhidePlaylist(name: String) {
        viewModelScope.launch {
            library.setPlaylistHidden(name, hidden = false)
            hiddenList.value = library.fetchAllPlaylistsIncludingHidden().filter { it.hidden }
        }
    }

    fun addTrackToPlaylist(playlistName: String, track: Track) {
        viewModelScope.launch {
            library.addTrackToPlaylist(playlistName, track.id)
        }
    }

    fun shareTrack(track: Track, onUrl: (String) -> Unit) {
        viewModelScope.launch {
            val share = library.createShare(trackId = track.id, title = track.displayTitle)
            if (share != null && share.url.isNotBlank()) onUrl(share.url)
        }
    }

    // [descending] reverses the first key only: an artist's albums stay by year, an album's songs by number.
    private fun albumOrder(sort: LibrarySort, descending: Boolean): Comparator<Album> = when (sort) {
        LibrarySort.RecentlyAdded -> compareBy<Album> { it.added }.directed(descending)

        LibrarySort.Alphabetical ->
            compareBy<Album, String>(String.CASE_INSENSITIVE_ORDER) { it.title }.directed(descending)

        LibrarySort.Artist -> compareBy<Album, String>(String.CASE_INSENSITIVE_ORDER) { it.artist }
            .directed(descending)
            .thenBy { it.year }
    }

    private fun artistOrder(sort: LibrarySort, descending: Boolean): Comparator<Artist> = when (sort) {
        LibrarySort.RecentlyAdded -> compareBy<Artist> { a -> a.tracks.maxOfOrNull { it.added } ?: 0 }
        else -> compareBy(String.CASE_INSENSITIVE_ORDER) { it.name }
    }.directed(descending)

    private fun songOrder(sort: LibrarySort, descending: Boolean): Comparator<Track> = when (sort) {
        LibrarySort.RecentlyAdded -> compareBy<Track> { it.added }.directed(descending)

        LibrarySort.Alphabetical ->
            compareBy<Track, String>(String.CASE_INSENSITIVE_ORDER) { it.displayTitle }.directed(descending)

        LibrarySort.Artist -> compareBy<Track, String>(String.CASE_INSENSITIVE_ORDER) { it.albumArtist }
            .directed(descending)
            .thenBy(String.CASE_INSENSITIVE_ORDER) { it.album }
            .thenBy { it.trackNumber }
    }

    private fun <T> Comparator<T>.directed(descending: Boolean): Comparator<T> = if (descending) reversed() else this

    private fun playlistItems(
        snapshot: LibrarySnapshot?,
        playlists: List<Playlist>,
        liked: List<String>,
        isOffline: Boolean = false,
    ): List<PlaylistItem> {
        val likedTracks = snapshot?.tracks(liked).orEmpty()
        val likedItem = PlaylistItem(
            null,
            "",
            likedTracks.size,
            likedTracks.firstOrNull { it.hasCover }?.id,
            likedTracks,
        )
        // The server lists its liked-songs playlist too; the app shows likes from /api/v1/likes instead.
        val others = playlists.filterNot { it.liked }.mapNotNull { p ->
            val tracks = snapshot?.tracks(p.trackIds).orEmpty()
            if (isOffline && tracks.isEmpty()) return@mapNotNull null
            val songCount = if (isOffline) {
                tracks.size
            } else if (p.trackIds.isNotEmpty()) {
                p.trackIds.size
            } else {
                tracks.size
            }
            PlaylistItem(p, p.title, songCount, tracks.firstOrNull { it.hasCover }?.id, tracks)
        }
        val head = if (isOffline && likedTracks.isEmpty()) emptyList() else listOf(likedItem)
        return (head + others).sortedByDescending { it.playlist?.favorite == true }
    }

    private companion object {
        const val KEY_TAB = "tab"
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
