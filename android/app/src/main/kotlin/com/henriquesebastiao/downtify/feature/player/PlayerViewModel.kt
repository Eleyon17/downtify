package com.henriquesebastiao.downtify.feature.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.henriquesebastiao.downtify.core.data.catalog.CatalogRepository
import com.henriquesebastiao.downtify.core.data.catalog.ServerQueueRepository
import com.henriquesebastiao.downtify.core.data.library.LibraryRepository
import com.henriquesebastiao.downtify.core.data.session.ServerRepository
import com.henriquesebastiao.downtify.core.data.ServerResult
import com.henriquesebastiao.downtify.core.model.CatalogSource
import com.henriquesebastiao.downtify.core.model.Lyrics
import com.henriquesebastiao.downtify.core.model.PlaybackContext
import com.henriquesebastiao.downtify.core.model.PlaybackContextType
import com.henriquesebastiao.downtify.core.model.PlaybackSpeeds
import com.henriquesebastiao.downtify.core.model.Playlist
import com.henriquesebastiao.downtify.core.model.RemoteSong
import com.henriquesebastiao.downtify.core.model.ServerJob
import com.henriquesebastiao.downtify.core.model.ServerJobStatus
import com.henriquesebastiao.downtify.core.model.StreamVideo
import com.henriquesebastiao.downtify.core.model.Track
import com.henriquesebastiao.downtify.core.network.CatalogJson
import com.henriquesebastiao.downtify.core.network.dto.ArtistOverviewDto
import com.henriquesebastiao.downtify.core.network.dto.ArtistPopularSongDto
import com.henriquesebastiao.downtify.core.network.dto.ArtistTopAlbumDto
import com.henriquesebastiao.downtify.core.network.dto.CoverSearchResponseDto
import com.henriquesebastiao.downtify.core.player.PlayerController
import com.henriquesebastiao.downtify.core.player.PlayerEvent
import com.henriquesebastiao.downtify.core.player.PlayerState
import com.henriquesebastiao.downtify.core.player.PlayingStream
import com.henriquesebastiao.downtify.core.player.StreamEntry
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

/** Lyrics of the current track, loaded when the lyrics sheet opens. */
sealed interface LyricsState {
    data object Loading : LyricsState
    data class Loaded(val trackId: String, val lyrics: Lyrics) : LyricsState
}

/** Shared by the mini player and Now Playing (activity scope). */
@HiltViewModel
class PlayerViewModel @Inject constructor(
    private val player: PlayerController,
    private val library: LibraryRepository,
    server: ServerRepository,
    private val catalog: CatalogRepository,
    queue: ServerQueueRepository,
) : ViewModel() {
    val state: StateFlow<PlayerState> = player.state

    val hasMedia: StateFlow<Boolean> = player.hasMedia

    val events: SharedFlow<PlayerEvent> = player.events

    /**
     * The library track behind the playing stream, once it has been
     * downloaded: matched by title and artist, so the player can offer
     * the library actions (like, lyrics) without switching playback.
     */
    val streamTrack: StateFlow<Track?> =
        combine(player.state, library.library) { s, snapshot ->
            val stream = s.stream ?: return@combine null
            snapshot?.findTrack(stream.title, stream.artist)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    val isLiked: StateFlow<Boolean> =
        combine(player.state, library.likedIds, streamTrack) { s, liked, downloaded ->
            (s.track?.id ?: downloaded?.id)?.let { it in liked } == true
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), false)

    val serverName: StateFlow<String> = server.session.map { it?.serverName.orEmpty() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), "")

    /** The server's download job for the playing stream, if it asked for it. */
    val streamJob: StateFlow<ServerJob?> = combine(queue.jobs, player.state) { jobs, s ->
        val stream = s.stream ?: return@combine null
        jobs.values.firstOrNull { job ->
            job.status.isActive && (job.songId == stream.videoId || matches(stream, job))
        } ?: jobs.values.firstOrNull { job ->
            job.status == ServerJobStatus.Done && (job.songId == stream.videoId || matches(stream, job))
        } ?: jobs.values.firstOrNull { job ->
            job.status == ServerJobStatus.Error && (job.songId == stream.videoId || matches(stream, job))
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    private val lyricsState = MutableStateFlow<LyricsState>(LyricsState.Loading)
    val lyrics: StateFlow<LyricsState> = lyricsState.asStateFlow()

    val playlists: StateFlow<List<Playlist>> = library.playlists

    private val _artistOverview = MutableStateFlow<ArtistOverviewDto?>(null)
    val artistOverview: StateFlow<ArtistOverviewDto?> = _artistOverview.asStateFlow()

    /** How much later than their LRC the shown lyrics run, as set for that track on this phone. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val lyricsOffset: StateFlow<Long> = lyricsState
        .map { (it as? LyricsState.Loaded)?.trackId }
        .distinctUntilChanged()
        .flatMapLatest { id -> id?.let(library::lyricsOffset) ?: flowOf(0L) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), 0L)

    fun togglePlayPause() = player.togglePlayPause()
    fun next() = player.next()
    fun previous() = player.previous()
    fun seekTo(positionMs: Long) = player.seekTo(positionMs)
    fun skipBack() = player.skipBack()
    fun skipForward() = player.skipForward()
    fun cycleSpeed() = player.setSpeed(PlaybackSpeeds.next(state.value.speed))
    fun toggleShuffle() = player.toggleShuffle()
    fun cycleRepeat() = player.cycleRepeat()
    fun skipTo(index: Int) = player.skipTo(index)
    fun removeFromQueue(index: Int) = player.removeFromQueue(index)
    fun clearQueued() = player.clearQueued()
    fun moveInQueue(from: Int, after: Int, queued: Boolean) = player.moveInQueue(from, after, queued)
    fun dismissError() = player.dismissError()

    fun toggleLike() {
        val id = state.value.track?.id ?: streamTrack.value?.id ?: return
        val liked = isLiked.value
        viewModelScope.launch { library.setLiked(id, !liked) }
    }

    /** Asks the server to download the playing stream (it keeps streaming). */
    fun downloadStream() {
        val stream = state.value.stream ?: return
        val song = streamSong(stream) ?: return
        viewModelScope.launch { catalog.download(listOf(song), origin = "Requested from Now Playing") }
    }

    private fun matches(stream: PlayingStream, job: ServerJob): Boolean =
        job.title.equals(stream.title, ignoreCase = true) &&
            job.artist.equals(stream.artist, ignoreCase = true)

    private fun streamSong(stream: PlayingStream): RemoteSong? = runCatching {
        CatalogJson.song(Json.parseToJsonElement(stream.raw) as JsonObject)
    }.getOrNull()

    /** Loads the lyrics of the current track (cached by the repository). */
    fun loadLyrics() {
        val id = state.value.track?.id ?: streamTrack.value?.id ?: return
        val current = lyricsState.value
        if (current is LyricsState.Loaded && current.trackId == id) return
        lyricsState.value = LyricsState.Loading
        viewModelScope.launch { lyricsState.value = LyricsState.Loaded(id, library.lyrics(id)) }
    }

    /** Moves the shown lyrics [byMs] later (earlier when negative), for an LRC timed to another cut. */
    fun shiftLyrics(byMs: Long) {
        val id = (lyricsState.value as? LyricsState.Loaded)?.trackId ?: return
        viewModelScope.launch { library.shiftLyrics(id, byMs) }
    }

    /** Puts the shown lyrics back on their LRC's times. */
    fun resetLyricsOffset() {
        val id = (lyricsState.value as? LyricsState.Loaded)?.trackId ?: return
        viewModelScope.launch { library.resetLyricsOffset(id) }
    }

    fun loadArtistOverview(artistName: String) {
        val clean = artistName.trim()
        if (clean.isEmpty()) return
        if (_artistOverview.value?.artist?.equals(clean, ignoreCase = true) == true) return
        viewModelScope.launch {
            _artistOverview.value = library.artistOverview(clean)
        }
    }

    fun playLibraryFile(file: String) {
        val track = library.library.value?.tracks?.firstOrNull { it.file == file } ?: return
        player.play(
            listOf(track),
            0,
            PlaybackContext(PlaybackContextType.Songs, "", track.displayTitle),
        )
    }

    fun queueLibraryFile(file: String) {
        val track = library.library.value?.tracks?.firstOrNull { it.file == file } ?: return
        player.addToQueue(track)
    }

    private fun findLocalPopularTrack(song: ArtistPopularSongDto): Track? {
        val tracks = library.library.value?.tracks.orEmpty()
        val expectedArtist = song.artist.ifBlank { _artistOverview.value?.artist.orEmpty() }.trim()
        return song.localTrackId?.takeIf { it.isNotBlank() }?.let { id ->
            tracks.firstOrNull { it.id == id }
        } ?: song.localFile?.takeIf { it.isNotBlank() }?.let { f ->
            tracks.firstOrNull { it.file == f }
        } ?: tracks.firstOrNull { track ->
            track.displayTitle.equals(song.displayTitle, ignoreCase = true) && (
                expectedArtist.isBlank() ||
                    track.displayArtist.contains(expectedArtist, ignoreCase = true) ||
                    expectedArtist.contains(track.displayArtist, ignoreCase = true)
                )
        }
    }

    private fun popularRemoteSong(song: ArtistPopularSongDto): RemoteSong {
        val artistName = song.artist.ifBlank { _artistOverview.value?.artist.orEmpty() }.trim()
        val artists = if (artistName.isNotBlank()) listOf(artistName) else emptyList()
        val vid = song.streamVideoId
        val watchUrl = if (vid.isNotBlank()) "https://music.youtube.com/watch?v=$vid" else ""
        return RemoteSong(
            id = vid,
            title = song.displayTitle,
            artists = artists,
            album = song.displayAlbum,
            coverUrl = song.displayCover,
            durationSeconds = song.duration.toInt(),
            url = watchUrl,
            source = CatalogSource.YouTube,
            previewUrl = "",
            year = "",
            raw = CatalogJson.encodeSongRaw(
                id = vid,
                title = song.displayTitle,
                artists = artists,
                album = song.displayAlbum,
                coverUrl = song.displayCover,
                durationSeconds = song.duration.toInt(),
                url = watchUrl,
            ),
        )
    }

    fun playPopularSong(song: ArtistPopularSongDto) {
        val local = findLocalPopularTrack(song)
        if (local != null) {
            player.play(listOf(local), 0, PlaybackContext(PlaybackContextType.Songs, "", local.displayTitle))
        } else if (song.streamVideoId.isNotBlank()) {
            val remote = popularRemoteSong(song)
            player.playStreams(
                listOf(StreamEntry(remote, song.streamVideoId)),
                0,
                PlaybackContext(PlaybackContextType.Songs, "", song.displayTitle),
            )
        }
    }

    fun queuePopularSong(song: ArtistPopularSongDto) {
        val local = findLocalPopularTrack(song)
        if (local != null) {
            player.addToQueue(local)
        } else if (song.streamVideoId.isNotBlank()) {
            val remote = popularRemoteSong(song)
            player.appendStreams(listOf(StreamEntry(remote, song.streamVideoId)))
        }
    }

    fun queueTopAlbum(album: ArtistTopAlbumDto) {
        val expectedArtist = _artistOverview.value?.artist.orEmpty().trim()
        val localTracks = library.library.value?.tracks?.filter { track ->
            (album.localAlbumId != null && track.albumId == album.localAlbumId) || (
                track.album.equals(album.displayTitle, ignoreCase = true) && (
                    expectedArtist.isBlank() ||
                        track.displayArtist.contains(expectedArtist, ignoreCase = true) ||
                        track.albumArtist.contains(expectedArtist, ignoreCase = true)
                    )
                )
        }.orEmpty()
        if (localTracks.isNotEmpty()) {
            localTracks.forEach { player.addToQueue(it) }
            return
        }
        viewModelScope.launch {
            val url = album.resolvedUrl.ifBlank {
                val id = album.browseId.ifBlank { album.albumId }
                if (id.isNotBlank()) "https://music.youtube.com/browse/$id" else ""
            }
            if (url.isNotBlank()) {
                when (val res = catalog.resolve(url)) {
                    is ServerResult.Ok -> {
                        val tracks = res.value.tracks
                        val entries = tracks.mapNotNull { song ->
                            val vid = song.id.takeIf { it.isNotBlank() } ?: StreamVideo.videoIdOf(song)
                            if (vid != null) StreamEntry(song, vid) else null
                        }
                        if (entries.isNotEmpty()) {
                            player.appendStreams(entries)
                        }
                    }
                    else -> {}
                }
            }
        }
    }

    fun addTrackToPlaylist(playlistName: String, trackId: String, onDone: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val ok = library.addTrackToPlaylist(playlistName, trackId)
            onDone(ok)
        }
    }

    fun createPlaylistAndAddTrack(name: String, isPublic: Boolean, trackId: String, onDone: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val created = library.createPlaylist(name, isPublic)
            val added = if (created) library.addTrackToPlaylist(name.trim(), trackId) else false
            onDone(added)
        }
    }

    fun addCurrentTrackToPlaylist(playlistName: String, onDone: (Boolean) -> Unit = {}) {
        val id = state.value.track?.id ?: streamTrack.value?.id ?: return
        viewModelScope.launch {
            val ok = library.addTrackToPlaylist(playlistName, id)
            onDone(ok)
        }
    }

    fun createPlaylistAndAddCurrentTrack(name: String, isPublic: Boolean, onDone: (Boolean) -> Unit = {}) {
        val id = state.value.track?.id ?: streamTrack.value?.id ?: return
        viewModelScope.launch {
            val created = library.createPlaylist(name, isPublic)
            val added = if (created) library.addTrackToPlaylist(name.trim(), id) else false
            onDone(added)
        }
    }

    fun shareCurrentTrack(onUrl: (String) -> Unit) {
        val current = state.value.track ?: streamTrack.value ?: return
        viewModelScope.launch {
            val share = library.createShare(trackId = current.id, title = current.displayTitle)
            if (share != null && share.url.isNotBlank()) {
                onUrl(share.url)
            }
        }
    }

    fun searchCurrentTrackCovers(query: String? = null, onResult: (CoverSearchResponseDto?) -> Unit) {
        val current = state.value.track ?: streamTrack.value ?: return
        viewModelScope.launch {
            val res = library.searchCovers(
                artist = current.displayArtist,
                title = current.album,
                track = current.displayTitle,
                query = query,
                trackId = current.id,
            )
            onResult(res)
        }
    }

    fun applyCurrentTrackCover(url: String, lock: Boolean, onDone: (Boolean) -> Unit = {}) {
        val current = state.value.track ?: streamTrack.value ?: return
        viewModelScope.launch {
            val ok = library.applyCover(
                trackId = current.id,
                artist = current.displayArtist,
                album = current.album,
                url = url,
                scope = if (current.album.isNotBlank()) "album" else "track",
                lock = lock,
            )
            onDone(ok)
        }
    }

    fun unlockCurrentTrackCover(onDone: (Boolean) -> Unit = {}) {
        val current = state.value.track ?: streamTrack.value ?: return
        viewModelScope.launch {
            val ok = library.unlockCover(
                trackId = current.id,
                artist = current.displayArtist,
                album = current.album,
                scope = if (current.album.isNotBlank()) "album" else "track",
            )
            onDone(ok)
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
