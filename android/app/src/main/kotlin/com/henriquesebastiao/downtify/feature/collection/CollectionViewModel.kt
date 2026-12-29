package com.henriquesebastiao.downtify.feature.collection

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.henriquesebastiao.downtify.core.data.invites.InvitesRepository
import com.henriquesebastiao.downtify.core.data.library.LibraryRepository
import com.henriquesebastiao.downtify.core.data.offline.OfflineRepository
import com.henriquesebastiao.downtify.core.data.session.ServerRepository
import com.henriquesebastiao.downtify.core.model.BlendPlaylist
import com.henriquesebastiao.downtify.core.model.BlendUnitingTrack
import com.henriquesebastiao.downtify.core.model.CatalogSource
import com.henriquesebastiao.downtify.core.model.InviteUserSummary
import com.henriquesebastiao.downtify.core.model.PlaybackContext
import com.henriquesebastiao.downtify.core.model.PlaybackContextType
import com.henriquesebastiao.downtify.core.model.Playlist
import com.henriquesebastiao.downtify.core.model.RemoteSong
import com.henriquesebastiao.downtify.core.model.Track
import com.henriquesebastiao.downtify.core.network.CatalogJson
import com.henriquesebastiao.downtify.core.network.dto.MobileUserDto
import com.henriquesebastiao.downtify.core.network.dto.PlaylistSuggestionItemDto
import com.henriquesebastiao.downtify.core.player.PlayerController
import com.henriquesebastiao.downtify.core.player.RemotePlayback
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class CollectionKind { Album, Playlist, Liked }

data class CollectionUiState(
    val loading: Boolean = true,
    val notFound: Boolean = false,
    val kind: CollectionKind = CollectionKind.Album,
    val title: String = "",
    val artist: String = "",
    val artistId: String = "",
    val year: String = "",
    val tracks: List<Track> = emptyList(),
    val coverTrackId: String? = null,
    /** For a playlist with its own cover on the server. */
    val playlist: Playlist? = null,
    val currentTrackId: String? = null,
    val isPlaying: Boolean = false,
    /** This album/playlist is what's loaded in the player. */
    val isCurrentContext: Boolean = false,
    val likedIds: Set<String> = emptySet(),
    val offline: CollectionOffline = CollectionOffline(),
    val favoriteBusy: Boolean = false,
    val favoriteError: Boolean = false,
    val suggestions: List<PlaylistSuggestionItemDto> = emptyList(),
    val loadingSuggestions: Boolean = false,
    val addingSuggestionIds: Set<String> = emptySet(),
    val addedSuggestionIds: Set<String> = emptySet(),
    val users: List<MobileUserDto> = emptyList(),
    val blendDetail: BlendPlaylist? = null,
    val invitePeers: List<InviteUserSummary> = emptyList(),
    val refreshingBlend: Boolean = false,
    val sendingBlendInvite: Boolean = false,
    val blendInviteError: String? = null,
    val isOffline: Boolean = false,
    val isAdmin: Boolean = false,
) {
    val durationSeconds: Double get() = tracks.sumOf { it.duration }
}

/** Whether this collection is kept on the phone, and how far its download got. */
data class CollectionOffline(
    val kept: Boolean = false,
    val downloaded: Int = 0,
    val total: Int = 0,
    /** Tracks of this collection with a copy on the phone (kept here or by another collection). */
    val downloadedIds: Set<String> = emptySet(),
) {
    val isComplete: Boolean get() = kept && total > 0 && downloaded == total
}

/** An album, a playlist or Liked songs: a header and its tracks. */
@Suppress("TooManyFunctions")
@HiltViewModel
class CollectionViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val library: LibraryRepository,
    private val player: PlayerController,
    private val offline: OfflineRepository,
    private val remotePlayback: RemotePlayback,
    private val invites: InvitesRepository,
    private val server: ServerRepository,
) : ViewModel() {
    private val albumId: String? = savedState["albumId"]
    private val initialPlaylistName: String? = savedState["name"]
    private val activePlaylistName = MutableStateFlow(initialPlaylistName)
    val kind = when {
        albumId != null -> CollectionKind.Album
        initialPlaylistName != null -> CollectionKind.Playlist
        else -> CollectionKind.Liked
    }

    private val contextType = when (kind) {
        CollectionKind.Album -> PlaybackContextType.Album
        CollectionKind.Playlist -> PlaybackContextType.Playlist
        CollectionKind.Liked -> PlaybackContextType.Liked
    }

    private val refId: String get() = albumId ?: activePlaylistName.value.orEmpty()
    private val mutableFavoriteBusy = MutableStateFlow(false)
    val favoriteBusy = mutableFavoriteBusy.asStateFlow()
    private val mutableFavoriteError = MutableStateFlow(false)
    val favoriteError = mutableFavoriteError.asStateFlow()
    private val mutableSuggestions = MutableStateFlow<List<PlaylistSuggestionItemDto>>(emptyList())
    val suggestions = mutableSuggestions.asStateFlow()
    private val mutableLoadingSuggestions = MutableStateFlow(false)
    val loadingSuggestions = mutableLoadingSuggestions.asStateFlow()
    private val mutableAddingSuggestionIds = MutableStateFlow<Set<String>>(emptySet())
    val addingSuggestionIds = mutableAddingSuggestionIds.asStateFlow()
    private val mutableAddedSuggestionIds = MutableStateFlow<Set<String>>(emptySet())
    val addedSuggestionIds = mutableAddedSuggestionIds.asStateFlow()
    private val mutableUsers = MutableStateFlow<List<MobileUserDto>>(emptyList())
    val users = mutableUsers.asStateFlow()
    private val mutableRefreshingBlend = MutableStateFlow(false)
    val refreshingBlend = mutableRefreshingBlend.asStateFlow()
    private val mutableSendingBlendInvite = MutableStateFlow(false)
    val sendingBlendInvite = mutableSendingBlendInvite.asStateFlow()
    private val mutableBlendInviteError = MutableStateFlow<String?>(null)
    val blendInviteError = mutableBlendInviteError.asStateFlow()
    val blendDetails: StateFlow<Map<String, BlendPlaylist>> = invites.blendDetails
    val blends: StateFlow<List<BlendPlaylist>> = invites.blends
    val invitePeers: StateFlow<List<InviteUserSummary>> = invites.peers
    val playlists: StateFlow<List<Playlist>> = library.playlists
    val isAdmin: StateFlow<Boolean> = invites.profile
        .map { it?.role?.equals("admin", ignoreCase = true) == true }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            invites.profile.value?.role?.equals("admin", ignoreCase = true) == true,
        )

    private fun findMatchingBlend(playlistName: String?): BlendPlaylist? {
        val clean = playlistName?.trim().orEmpty()
        if (clean.isEmpty()) return null
        val pl = library.playlists.value.firstOrNull { it.name == clean }
        val explicitId = pl?.blendId?.takeIf { it.isNotBlank() }
        return invites.blends.value.firstOrNull { b ->
            (explicitId != null && b.id == explicitId) ||
                b.playlistName.equals(clean, ignoreCase = true) ||
                b.name.equals(clean, ignoreCase = true)
        }
    }

    private fun isCurrentPlaylistBlend(): Boolean {
        val clean = activePlaylistName.value?.trim().orEmpty()
        if (clean.isEmpty()) return false
        val pl = library.playlists.value.firstOrNull { it.name == clean }
        return pl?.blend == true || !pl?.blendId.isNullOrBlank() || findMatchingBlend(clean) != null
    }

    init {
        if (kind == CollectionKind.Playlist) {
            if (!isCurrentPlaylistBlend()) {
                loadSuggestions()
            }
            viewModelScope.launch {
                invites.refreshBlends()
                val currentName = activePlaylistName.value
                val match = library.playlists.value.firstOrNull { it.name == currentName }
                val matchedBlend = findMatchingBlend(currentName)
                val bid = match?.blendId?.takeIf { it.isNotBlank() } ?: matchedBlend?.id
                if (!bid.isNullOrBlank()) {
                    mutableSuggestions.value = emptyList()
                    mutableLoadingSuggestions.value = false
                    invites.loadBlendDetail(bid)
                }
            }
        }
    }

    val uiState: StateFlow<CollectionUiState> = combine(
        combine(library.library, library.playlists, activePlaylistName, ::Triple),
        library.likedIds,
        player.nowPlaying,
        offline.state,
        server.isOffline,
    ) { (snapshot, playlists, currentPlaylistName), liked, playing, offlineState, isOffline ->
        if (snapshot == null) return@combine CollectionUiState(kind = kind, isOffline = isOffline)
        val downloadedIds = offlineState?.files?.keys.orEmpty()
        val base = CollectionUiState(
            loading = false,
            kind = kind,
            currentTrackId = playing.trackId,
            isPlaying = playing.isPlaying,
            likedIds = liked.toSet(),
            isOffline = isOffline,
        )
        val rawState = when (kind) {
            CollectionKind.Album -> snapshot.albumsById[albumId]?.let { album ->
                base.copy(
                    title = album.title,
                    artist = album.artist,
                    artistId = album.artistId,
                    year = album.year,
                    tracks = album.tracks,
                    coverTrackId = album.coverTrackId,
                )
            }

            CollectionKind.Playlist -> playlists.firstOrNull { it.name == currentPlaylistName }?.let { p ->
                val tracks = snapshot.tracks(p.trackIds)
                base.copy(
                    title = p.title,
                    tracks = tracks,
                    playlist = p,
                    coverTrackId = tracks.firstOrNull {
                        it.hasCover
                    }?.id,
                )
            }

            CollectionKind.Liked -> {
                val tracks = snapshot.tracks(liked)
                base.copy(tracks = tracks, coverTrackId = tracks.firstOrNull { it.hasCover }?.id)
            }
        } ?: base.copy(notFound = true)
        val state = if (isOffline && !rawState.notFound) {
            rawState.copy(tracks = rawState.tracks.filter { it.id in downloadedIds })
        } else {
            rawState
        }
        val kept = offlineState?.kept(contextType, refId)
        state.copy(
            isCurrentContext = playing.context == context(state.title),
            offline = CollectionOffline(
                kept = kept != null,
                downloaded = kept?.progress?.downloaded ?: 0,
                total = kept?.progress?.total ?: 0,
                downloadedIds =
                    rawState.tracks.map { it.id }.filterTo(mutableSetOf()) { it in downloadedIds },
            ),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), CollectionUiState(kind = kind))

    fun play(index: Int, shuffle: Boolean = false) {
        val state = uiState.value
        player.play(state.tracks, index, context(state.title), shuffle)
    }

    /** The big play button: pause/resume when this is what's playing, else play from the top. */
    fun playOrPause() {
        if (uiState.value.isCurrentContext) player.togglePlayPause() else play(0)
    }

    fun shuffle() = play(0, shuffle = true)

    fun addToQueue(track: Track) = player.addToQueue(track)

    fun toggleLike(track: Track) {
        viewModelScope.launch { library.setLiked(track.id, track.id !in uiState.value.likedIds) }
    }

    fun toggleFavorite() {
        val playlist = uiState.value.playlist ?: return
        if (!playlist.favoriteSupported || mutableFavoriteBusy.value) return
        mutableFavoriteBusy.value = true
        mutableFavoriteError.value = false
        viewModelScope.launch {
            try {
                mutableFavoriteError.value = !library.setPlaylistFavorite(playlist.name, !playlist.favorite)
            } finally {
                mutableFavoriteBusy.value = false
            }
        }
    }

    /** Keeps this collection on the phone, or removes its copies. */
    fun toggleOffline() {
        val keep = !uiState.value.offline.kept
        viewModelScope.launch { offline.setKept(contextType, refId, keep) }
    }

    fun loadSuggestions() {
        val name = activePlaylistName.value ?: return
        if (isCurrentPlaylistBlend()) {
            mutableSuggestions.value = emptyList()
            mutableLoadingSuggestions.value = false
            return
        }
        if (mutableLoadingSuggestions.value) return
        mutableLoadingSuggestions.value = true
        viewModelScope.launch {
            try {
                if (isCurrentPlaylistBlend()) {
                    mutableSuggestions.value = emptyList()
                } else {
                    mutableSuggestions.value = library.playlistSuggestions(name)
                }
            } finally {
                mutableLoadingSuggestions.value = false
            }
        }
    }

    private fun findLocalSuggestion(item: PlaylistSuggestionItemDto): Track? {
        val allTracks = library.library.value?.tracks.orEmpty()
        return item.trackId.takeIf { it.isNotBlank() }?.let { tid ->
            allTracks.firstOrNull { it.id == tid }
        } ?: item.displayFile.takeIf { it.isNotBlank() }?.let { path ->
            allTracks.firstOrNull { it.file == path }
        }
    }

    fun playSuggestedSong(item: PlaylistSuggestionItemDto) {
        val matchingLocal = findLocalSuggestion(item)
        if (matchingLocal != null) {
            val playlistTracks = uiState.value.tracks
            val idx = playlistTracks.indexOfFirst { it.id == matchingLocal.id }
            if (idx >= 0) {
                player.play(playlistTracks, idx, context(uiState.value.title))
            } else {
                player.play(listOf(matchingLocal), 0, context(uiState.value.title))
            }
            return
        }

        viewModelScope.launch {
            val artists = if (item.displayArtist.isNotBlank()) listOf(item.displayArtist) else emptyList()
            val resolvedUrl = item.url.ifBlank {
                if (item.displayId.isNotBlank()) "https://music.youtube.com/watch?v=${item.displayId}" else ""
            }
            val remote = RemoteSong(
                id = item.displayId,
                title = item.displayTitle,
                artists = artists,
                album = item.displayAlbum,
                coverUrl = item.displayCover,
                durationSeconds = 0,
                url = resolvedUrl,
                source = CatalogSource.YouTube,
                previewUrl = "",
                year = "",
                raw = CatalogJson.encodeSongRaw(
                    id = item.displayId,
                    title = item.displayTitle,
                    artists = artists,
                    album = item.displayAlbum,
                    coverUrl = item.displayCover,
                    url = resolvedUrl,
                ),
            )
            remotePlayback.play(
                listOf(remote),
                0,
                PlaybackContext(
                    PlaybackContextType.Playlist,
                    activePlaylistName.value.orEmpty(),
                    activePlaylistName.value.orEmpty(),
                ),
            )
        }
    }

    fun addSuggestedSong(item: PlaylistSuggestionItemDto) {
        val name = activePlaylistName.value ?: return
        if (isCurrentPlaylistBlend()) return
        val id = item.displayId.ifBlank { item.displayTitle }
        if (mutableAddingSuggestionIds.value.contains(id) || mutableAddedSuggestionIds.value.contains(id)) return
        mutableAddingSuggestionIds.update { it + id }
        viewModelScope.launch {
            try {
                val localTrackId = item.trackId.ifBlank { findLocalSuggestion(item)?.id.orEmpty() }
                val ok = if (localTrackId.isNotBlank()) {
                    library.addTrackToPlaylist(name, localTrackId)
                } else {
                    library.addSuggestionToPlaylist(name, item)
                }
                if (ok) {
                    mutableAddedSuggestionIds.update { it + id }
                }
            } finally {
                mutableAddingSuggestionIds.update { it - id }
            }
        }
    }

    fun addTrackToPlaylist(targetPlaylist: String, track: Track) {
        viewModelScope.launch { library.addTrackToPlaylist(targetPlaylist, track.id) }
    }

    fun removeTrackFromPlaylist(track: Track) {
        val name = activePlaylistName.value ?: return
        viewModelScope.launch { library.removeTrackFromPlaylist(name, track.id) }
    }

    fun toggleVisibility() {
        val p = uiState.value.playlist ?: return
        viewModelScope.launch { library.setPlaylistVisibility(p.name, !p.isPublic) }
    }

    fun clonePlaylist(newName: String) {
        val p = uiState.value.playlist ?: return
        viewModelScope.launch { library.clonePlaylist(p.name, newName.trim()) }
    }

    fun toggleHidden() {
        val p = uiState.value.playlist ?: return
        viewModelScope.launch { library.setPlaylistHidden(p.name, !p.hidden) }
    }

    fun renamePlaylist(newName: String) {
        val p = uiState.value.playlist ?: return
        viewModelScope.launch {
            val renamed = library.renamePlaylist(p.name, newName.trim())
            if (!renamed.isNullOrBlank()) {
                activePlaylistName.value = renamed
                if (p.blend) invites.refreshBlends()
            }
        }
    }

    fun deletePlaylist(onDeleted: () -> Unit) {
        val p = uiState.value.playlist ?: return
        viewModelScope.launch {
            if (p.blend && p.blendId.isNotBlank()) {
                if (invites.leaveBlend(p.blendId)) {
                    library.sync(refresh = false)
                    onDeleted()
                }
            } else if (library.deletePlaylist(p.name)) {
                onDeleted()
            }
        }
    }

    fun ensureBlendLoaded(blendId: String) {
        if (blendId.isBlank()) return
        viewModelScope.launch {
            invites.loadBlendDetail(blendId)
        }
    }

    fun searchInvitePeers(query: String) {
        viewModelScope.launch {
            invites.searchPeers(query)
        }
    }

    fun refreshBlendMix(blendId: String) {
        if (blendId.isBlank() || mutableRefreshingBlend.value) return
        mutableRefreshingBlend.value = true
        viewModelScope.launch {
            try {
                invites.refreshBlendMix(blendId)
                library.sync(refresh = false)
            } finally {
                mutableRefreshingBlend.value = false
            }
        }
    }

    fun inviteToBlend(
        blend: BlendPlaylist,
        peerId: Int?,
        username: String,
        message: String,
        onSent: () -> Unit,
    ) {
        if (mutableSendingBlendInvite.value) return
        mutableSendingBlendInvite.value = true
        mutableBlendInviteError.value = null
        viewModelScope.launch {
            try {
                invites.sendInvite(
                    recipientId = peerId,
                    username = username,
                    title = blend.name,
                    message = message,
                    blendId = blend.id,
                ).onSuccess {
                    invites.clearPeers()
                    onSent()
                }.onFailure { err ->
                    mutableBlendInviteError.value = err.message
                }
            } finally {
                mutableSendingBlendInvite.value = false
            }
        }
    }

    fun clearBlendInviteError() {
        mutableBlendInviteError.value = null
    }

    fun playUnitingTrack(uniting: BlendUnitingTrack) {
        val tracks = uiState.value.tracks
        if (tracks.isEmpty()) return
        val idx = tracks.indexOfFirst { t ->
            (uniting.trackId.isNotBlank() && t.id == uniting.trackId) ||
                (uniting.file.isNotBlank() && t.file == uniting.file)
        }
        play(if (idx >= 0) idx else 0)
    }

    fun loadUsers() {
        viewModelScope.launch { mutableUsers.value = library.listUsers() }
    }

    fun changeOwner(ownerId: Int) {
        val p = uiState.value.playlist ?: return
        viewModelScope.launch { library.changePlaylistOwner(p.name, ownerId) }
    }

    fun shareCollection(onShareUrl: (String) -> Unit) {
        val state = uiState.value
        viewModelScope.launch {
            val share = when (state.kind) {
                CollectionKind.Playlist -> library.createShare(
                    playlist = activePlaylistName.value,
                    title = state.title,
                )
                CollectionKind.Album -> state.tracks.firstOrNull()?.let {
                    library.createShare(trackId = it.id, title = state.title)
                }
                CollectionKind.Liked -> null
            }
            val url = share?.url.orEmpty()
            if (url.isNotBlank()) onShareUrl(url)
        }
    }

    fun shareTrack(track: Track, onShareUrl: (String) -> Unit) {
        viewModelScope.launch {
            val url = library.createShare(trackId = track.id, title = track.displayTitle)?.url.orEmpty()
            if (url.isNotBlank()) onShareUrl(url)
        }
    }

    private fun context(title: String) = when (kind) {
        CollectionKind.Album -> PlaybackContext(PlaybackContextType.Album, albumId.orEmpty(), title)
        CollectionKind.Playlist -> PlaybackContext(
            PlaybackContextType.Playlist,
            activePlaylistName.value.orEmpty(),
            title,
        )
        CollectionKind.Liked -> PlaybackContext(PlaybackContextType.Liked, "", title)
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
