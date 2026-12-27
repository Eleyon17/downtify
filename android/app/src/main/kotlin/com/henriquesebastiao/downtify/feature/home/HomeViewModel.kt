package com.henriquesebastiao.downtify.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.henriquesebastiao.downtify.core.data.invites.InvitesRepository
import com.henriquesebastiao.downtify.core.data.library.LibraryRepository
import com.henriquesebastiao.downtify.core.data.library.LibrarySnapshot
import com.henriquesebastiao.downtify.core.data.library.RecentsRepository
import com.henriquesebastiao.downtify.core.data.library.SyncStatus
import com.henriquesebastiao.downtify.core.data.offline.OfflineRepository
import com.henriquesebastiao.downtify.core.data.session.ConnectionState
import com.henriquesebastiao.downtify.core.data.session.ServerRepository
import com.henriquesebastiao.downtify.core.data.sync.SyncCoordinator
import com.henriquesebastiao.downtify.core.model.Album
import com.henriquesebastiao.downtify.core.model.BlendPlaylist
import com.henriquesebastiao.downtify.core.model.PlaybackContext
import com.henriquesebastiao.downtify.core.model.PlaybackContextType
import com.henriquesebastiao.downtify.core.model.Playlist
import com.henriquesebastiao.downtify.core.model.RecentContext
import com.henriquesebastiao.downtify.core.model.Track
import com.henriquesebastiao.downtify.core.model.UserProfile
import com.henriquesebastiao.downtify.core.network.dto.ListeningStatsRecentPlayDto
import com.henriquesebastiao.downtify.core.network.dto.SuggestedMixDto
import com.henriquesebastiao.downtify.core.player.PlayerController
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class ServerStatus { Streaming, Syncing, Unreachable, DifferentServer }

data class SuggestedMixArtistUi(
    val name: String,
    val coverTrackId: String? = null,
)

data class SuggestedMixUi(
    val title: String = "Suggested Mix",
    val subtitle: String = "",
    val topArtists: List<SuggestedMixArtistUi> = emptyList(),
    val tracks: List<Track> = emptyList(),
)

data class HomeUiState(
    val loading: Boolean = true,
    val serverName: String = "",
    val status: ServerStatus = ServerStatus.Streaming,
    /** "Jump back in": recent contexts, or — before anything was played — Liked songs and the newest albums. */
    val jumpBackIn: List<RecentContext> = emptyList(),
    val recentlyAdded: List<Album> = emptyList(),
    val favoritePlaylists: List<Playlist> = emptyList(),
    val suggestedMix: SuggestedMixUi? = null,
    val refreshing: Boolean = false,
    val libraryEmpty: Boolean = false,
    /** What the server can do (`capabilities`): the shortcuts below "Recently added". */
    val showDiscover: Boolean = false,
    val showPodcasts: Boolean = false,
    /** Recently played library tracks (index 0 = Spotlight, 1..4 = Recently Played rail). */
    val recentTracks: List<Track> = emptyList(),
    val playingTrackId: String? = null,
    val isPlaying: Boolean = false,
    val playlists: List<Playlist> = emptyList(),
    val blends: List<BlendPlaylist> = emptyList(),
    val storyBlend: BlendPlaylist? = null,
    val profile: UserProfile? = null,
    val inviteBadgeCount: Int = 0,
    val isOffline: Boolean = false,
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val library: LibraryRepository,
    recents: RecentsRepository,
    private val server: ServerRepository,
    private val sync: SyncCoordinator,
    private val player: PlayerController,
    private val invites: InvitesRepository,
    private val offline: OfflineRepository,
) : ViewModel() {

    private val remoteMix = MutableStateFlow<SuggestedMixDto?>(null)
    private val remoteRecentPlays = MutableStateFlow<List<ListeningStatsRecentPlayDto>>(emptyList())
    private val storyBlendId = MutableStateFlow<String?>(null)

    init {
        viewModelScope.launch {
            fetchRemoteHomeData()
            library.successfulSync.collect {
                fetchRemoteHomeData()
            }
        }
    }

    private suspend fun fetchRemoteHomeData() {
        invites.refresh()
        library.suggestedMix()?.let { remoteMix.value = it }
        library.myStats(days = 0)?.let { stats ->
            val plays = stats.window(allTime = true).recentPlays.ifEmpty { stats.recentPlays }
            if (plays.isNotEmpty()) {
                remoteRecentPlays.value = plays
            }
        }
    }

    val uiState: StateFlow<HomeUiState> = combine(
        combine(library.library, library.likedIds, library.playlists, ::Triple),
        combine(recents.recents(RECENT_CONTEXT_LIMIT), remoteMix, remoteRecentPlays, ::Triple),
        combine(
            library.syncStatus,
            combine(invites.profile, invites.badgeCount, ::Pair),
            combine(invites.blends, invites.blendDetails, storyBlendId, ::Triple),
            ::Triple,
        ),
        combine(
            combine(server.connection, server.session, server.serverInfo, ::Triple),
            combine(server.isOffline, offline.state, ::Pair),
            ::Pair,
        ),
        combine(player.nowPlaying, player.recentTrackIds, ::Pair),
    ) { libGroup, mixGroup, inviteGroup, serverPair, playerGroup ->
        val (rawSnapshot, _, playlists) = libGroup
        val (_, mixDto, serverRecentPlays) = mixGroup
        val (syncStatus, profilePair, blendGroup) = inviteGroup
        val (profile, badgeCount) = profilePair
        val (activeBlends, blendDetails, currentStoryId) = blendGroup
        val (serverGroup, offlinePair) = serverPair
        val (connection, session, info) = serverGroup
        val (isOffline, offlineState) = offlinePair
        val downloadedIds = offlineState?.files?.keys.orEmpty()
        val snapshot = if (rawSnapshot != null && isOffline) {
            LibrarySnapshot(rawSnapshot.tracks.filter { it.id in downloadedIds })
        } else {
            rawSnapshot
        }
        val (playing, playedIds) = playerGroup
        val resolvedStory = currentStoryId?.let { id ->
            blendDetails[id] ?: activeBlends.firstOrNull { it.id == id }
        }
        val newest = snapshot?.albums.orEmpty().sortedByDescending { it.added }
        val mixUi = if (snapshot != null && !snapshot.isEmpty) {
            val byFile = snapshot.tracks.associateBy { it.file }
            val resolvedTracks = mixDto?.tracks.orEmpty().mapNotNull { t ->
                snapshot.byId[t.trackId] ?: byFile[t.file]
            }.ifEmpty {
                snapshot.tracks.take(25)
            }
            // The 5 artists that appear the most in the mix songs
            val topMixArtists = resolvedTracks
                .map { it.displayArtist.ifBlank { it.albumArtist.ifBlank { it.artist } } }
                .filter { it.isNotBlank() }
                .groupingBy { it }
                .eachCount()
                .entries
                .sortedByDescending { it.value }
                .take(5)
                .map { (artistName, _) ->
                    val coverId = resolvedTracks.firstOrNull {
                        it.hasCover && (it.displayArtist.equals(artistName, ignoreCase = true) ||
                            it.albumArtist.equals(artistName, ignoreCase = true) ||
                            it.artist.contains(artistName, ignoreCase = true))
                    }?.id ?: snapshot.artists.firstOrNull {
                        it.name.equals(artistName, ignoreCase = true)
                    }?.coverTrackId
                    SuggestedMixArtistUi(name = artistName, coverTrackId = coverId)
                }

            val resolvedArtists = topMixArtists.ifEmpty {
                mixDto?.topArtists.orEmpty().map { a ->
                    val coverId = byFile[a.coverFile]?.id
                        ?: snapshot.tracks.firstOrNull {
                            it.hasCover && (
                                it.albumArtist.equals(a.name, ignoreCase = true) ||
                                    it.artist.contains(a.name, ignoreCase = true)
                                )
                        }?.id
                    SuggestedMixArtistUi(name = a.name, coverTrackId = coverId)
                }.ifEmpty {
                    snapshot.artists.take(5).map { SuggestedMixArtistUi(it.name, it.coverTrackId) }
                }
            }
            if (resolvedTracks.isNotEmpty()) {
                val subtitle = mixDto?.subtitle?.takeIf { it.isNotBlank() } ?: run {
                    val names = resolvedArtists.take(3).map { it.name }.filter { it.isNotBlank() }
                    when (names.size) {
                        0 -> "Your personalized daily mix"
                        1 -> "Your personalized mix featuring ${names[0]}"
                        2 -> "Your personalized mix including ${names[0]} and ${names[1]}"
                        else -> "Your personalized mix including ${names[0]}, ${names[1]}, and ${names[2]}..."
                    }
                }
                SuggestedMixUi(
                    title = mixDto?.title?.ifBlank { "Suggested Mix" } ?: "Suggested Mix",
                    subtitle = subtitle,
                    topArtists = resolvedArtists.take(5),
                    tracks = resolvedTracks,
                )
            } else {
                null
            }
        } else {
            null
        }
        val resolvedRecentTracks = if (snapshot != null) {
            val byFile = snapshot.tracks.associateBy { it.file }
            val byNormFile = snapshot.tracks.associateBy { it.file.trimStart('/') }
            val byTitleArtist = snapshot.tracks.associateBy {
                it.displayTitle.lowercase() to it.displayArtist.lowercase()
            }
            val list = ArrayList<Track>(RECENT_TRACK_LIMIT)
            fun addTrack(track: Track?) {
                if (track == null || list.size >= RECENT_TRACK_LIMIT) return
                if (list.lastOrNull()?.id == track.id) return
                list += track
            }
            playing.trackId?.let { addTrack(snapshot.byId[it]) }
            playedIds.forEach { addTrack(snapshot.byId[it]) }
            serverRecentPlays.forEach { entry ->
                val rawFile = entry.file.trim()
                val match = (if (rawFile.isNotEmpty()) byFile[rawFile] ?: byNormFile[rawFile.trimStart('/')] else null)
                    ?: byTitleArtist[entry.title.trim().lowercase() to entry.artist.trim().lowercase()]
                addTrack(match)
            }
            list
        } else {
            emptyList()
        }
        val filteredPlaylists = if (isOffline) {
            playlists.mapNotNull { pl ->
                val playableIds = pl.trackIds.filter { it in downloadedIds }
                if (playableIds.isEmpty()) null else pl.copy(trackIds = playableIds)
            }
        } else {
            playlists
        }
        val filteredBlends = if (isOffline) {
            activeBlends.mapNotNull { bl ->
                val sourceIds = bl.trackIds.ifEmpty {
                    playlists.firstOrNull { it.name == bl.playlistName }?.trackIds.orEmpty()
                }
                val playableIds = sourceIds.filter { it in downloadedIds }
                if (playableIds.isEmpty()) {
                    null
                } else {
                    bl.copy(trackIds = playableIds, trackCount = playableIds.size)
                }
            }
        } else {
            activeBlends
        }
        val homePlaylists = filteredPlaylists
            .filter { it.trackIds.isNotEmpty() && !it.hidden }
            .sortedWith(
                compareByDescending<Playlist> { it.liked }
                    .thenByDescending { it.favorite }
                    .thenBy { it.title.lowercase() },
            )
            .take(HOME_PLAYLIST_LIMIT)
        HomeUiState(
            loading = rawSnapshot == null,
            serverName = session?.serverName.orEmpty().ifBlank { session?.baseUrl?.substringAfter("://").orEmpty() },
            status = when {
                connection == ConnectionState.DifferentServer -> ServerStatus.DifferentServer
                isOffline || syncStatus is SyncStatus.Failed -> ServerStatus.Unreachable
                syncStatus == SyncStatus.Syncing -> ServerStatus.Syncing
                else -> ServerStatus.Streaming
            },
            jumpBackIn = emptyList(),
            recentlyAdded = newest.take(RECENTLY_ADDED_SIZE),
            favoritePlaylists = filteredPlaylists.filter { it.favorite && !it.liked }.sortedBy { it.title.lowercase() },
            suggestedMix = mixUi,
            refreshing = syncStatus == SyncStatus.Syncing,
            libraryEmpty = snapshot?.isEmpty == true,
            showDiscover = !isOffline && info?.capabilities?.discover == true,
            showPodcasts = !isOffline && info?.capabilities?.podcasts == true,
            recentTracks = resolvedRecentTracks,
            playingTrackId = playing.trackId,
            isPlaying = playing.isPlaying,
            playlists = homePlaylists,
            blends = filteredBlends,
            storyBlend = resolvedStory,
            profile = profile ?: session?.username?.takeIf { it.isNotBlank() }?.let { UserProfile(username = it) },
            inviteBadgeCount = badgeCount,
            isOffline = isOffline,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), HomeUiState())

    /** Pull to refresh: the server rescans its folder, then the app syncs. */
    fun refresh() = sync.requestSync(refresh = true)

    fun playSuggestedMix(preferredArtist: String? = null) {
        val mix = uiState.value.suggestedMix ?: return
        if (mix.tracks.isEmpty()) return
        val target = preferredArtist?.trim().orEmpty()
        val startIndex = if (target.isNotBlank()) {
            mix.tracks.indexOfFirst { track ->
                track.displayArtist.equals(target, ignoreCase = true) ||
                    track.albumArtist.equals(target, ignoreCase = true) ||
                    track.artist.contains(target, ignoreCase = true)
            }.coerceAtLeast(0)
        } else {
            0
        }
        player.recordRecentTrack(mix.tracks[startIndex].id)
        player.play(
            mix.tracks,
            startIndex,
            PlaybackContext(PlaybackContextType.Songs, "", mix.title),
            shuffle = false,
        )
    }

    fun playRecentTrack(track: Track) {
        if (player.nowPlaying.value.trackId == track.id) {
            player.togglePlayPause()
            return
        }
        player.recordRecentTrack(track.id)
        val ctx = if (track.albumId.isNotBlank()) {
            PlaybackContext(PlaybackContextType.Album, track.albumId, track.album.ifBlank { track.displayTitle })
        } else {
            PlaybackContext(PlaybackContextType.Songs, "", track.displayTitle)
        }
        player.play(listOf(track), 0, ctx)
    }

    fun playPlaylist(playlist: Playlist) {
        val rawTracks = library.library.value?.tracks(playlist.trackIds).orEmpty()
        val downloadedIds = offline.state.value?.files?.keys.orEmpty()
        val tracks = if (server.isOffline.value) {
            rawTracks.filter { it.id in downloadedIds }
        } else {
            rawTracks
        }
        if (tracks.isEmpty()) return
        player.recordRecentTrack(tracks.first().id)
        val ctx = if (playlist.liked) {
            PlaybackContext(PlaybackContextType.Liked, "", playlist.title)
        } else {
            PlaybackContext(PlaybackContextType.Playlist, playlist.name, playlist.title)
        }
        player.play(tracks, 0, ctx)
    }

    fun playBlend(blend: BlendPlaylist) {
        val pl = uiState.value.playlists.firstOrNull { it.name == blend.playlistName }
            ?: library.playlists.value.firstOrNull { it.name == blend.playlistName }
        val trackIds = blend.trackIds.ifEmpty { pl?.trackIds.orEmpty() }
        val rawTracks = library.library.value?.tracks(trackIds).orEmpty()
        val downloadedIds = offline.state.value?.files?.keys.orEmpty()
        val tracks = if (server.isOffline.value) {
            rawTracks.filter { it.id in downloadedIds }
        } else {
            rawTracks
        }
        if (tracks.isEmpty()) return
        player.recordRecentTrack(tracks.first().id)
        player.play(
            tracks,
            0,
            PlaybackContext(PlaybackContextType.Playlist, blend.playlistName, blend.name),
        )
    }

    fun setStoryBlend(blend: BlendPlaylist?) {
        storyBlendId.value = blend?.id
        if (blend != null) {
            viewModelScope.launch { invites.loadBlendDetail(blend.id) }
        }
    }

    private companion object {
        const val RECENT_TRACK_LIMIT = 100
        const val HOME_PLAYLIST_LIMIT = 6
        const val RECENT_CONTEXT_LIMIT = 12
        const val RECENTLY_ADDED_SIZE = 12
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
