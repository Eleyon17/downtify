package com.henriquesebastiao.downtify.core.player

import com.henriquesebastiao.downtify.core.data.library.LibrarySnapshot
import com.henriquesebastiao.downtify.core.model.Playlist
import com.henriquesebastiao.downtify.core.model.Track
import java.text.Normalizer
import java.util.Base64
import java.util.Locale

/** Immutable index rebuilt on local library changes, never on each car browse request. */
internal class CarLibrary(
    val snapshot: LibrarySnapshot,
    playlists: List<Playlist>,
    likedIds: List<String>,
    offlineIds: Set<String>,
) {
    data class Entry(
        val id: String,
        val title: String,
        val subtitle: String = "",
        val track: Track? = null,
        val coverTrackId: String? = null,
        val groupTitle: String? = null,
    )

    private val children = mutableMapOf<String, List<Entry>>()
    private val browseChildren = mutableMapOf<String, List<Entry>>()
    private val entries = mutableMapOf<String, Entry>()
    private val positions = mutableMapOf<String, Pair<String, Int>>()
    private val artistTracks = mutableMapOf<String, List<Track>>()
    private val searchableSongs: List<Pair<Entry, String>>
    private val searchableArtists: List<Pair<Entry, String>>
    private val searchableAlbums: List<Pair<Entry, String>>
    private val searchablePlaylists: List<Pair<Entry, String>>

    init {
        val tracks = snapshot.tracks.sortedWith(
            compareBy({ letterSortKey(it.displayTitle) }, { normalized(it.displayTitle) }, { it.id }),
        )
        addTracks(TRACKS, tracks)
        addTracks(FAVORITES, snapshot.tracks(likedIds))
        addTracks(OFFLINE, tracks.filter { it.id in offlineIds })
        children[PLAYLISTS] = playlists
            .filterNot { it.liked || it.hidden }
            .sortedWith(compareBy({ letterSortKey(it.title) }, { normalized(it.title) }, { it.name }))
            .map { playlist ->
                val id = folder("playlist", playlist.name)
                val playlistTracks = snapshot.tracks(playlist.trackIds).sortedWith(
                    compareBy({ letterSortKey(it.displayTitle) }, { normalized(it.displayTitle) }, { it.id }),
                )
                addTracks(id, playlistTracks, assignLetterGroup = true)
                Entry(
                    id,
                    playlist.title,
                    countLabel(TRACKS, playlistTracks.size),
                    coverTrackId = playlistTracks.firstOrNull { it.hasCover }?.id,
                )
            }
        children[ALBUMS] = snapshot.albums
            .sortedWith(compareBy({ letterSortKey(it.title) }, { normalized(it.title) }, { it.id }))
            .map { album ->
                val id = folder("album", album.id)
                addTracks(id, album.tracks)
                Entry(id, album.title, album.artist, coverTrackId = album.coverTrackId)
            }
        children[ARTISTS] = snapshot.artists
            .sortedWith(compareBy({ letterSortKey(it.name) }, { normalized(it.name) }, { it.id }))
            .map { artist ->
                val id = folder("artist", artist.id)
                artistTracks[id] = artist.tracks
                val albums = artist.albums
                    .sortedWith(compareBy({ letterSortKey(it.title) }, { normalized(it.title) }, { it.id }))
                    .map { album ->
                        Entry(folder("album", album.id), album.title, album.artist, coverTrackId = album.coverTrackId)
                    }
                if (albums.isEmpty()) {
                    addTracks(id, artist.tracks)
                } else {
                    val allSongsId = folder("artist_songs", artist.id)
                    addTracks(allSongsId, artist.tracks)
                    val allSongsEntry = Entry(
                        id = allSongsId,
                        title = "All songs",
                        subtitle = countLabel(TRACKS, artist.tracks.size),
                        coverTrackId = artist.coverTrackId,
                    )
                    children[id] = listOf(allSongsEntry) + albums
                }
                val subtitle = buildString {
                    if (artist.albums.isNotEmpty()) {
                        append(countLabel(ALBUMS, artist.albums.size))
                        append(" \u00B7 ")
                    }
                    append(countLabel(TRACKS, artist.tracks.size))
                }
                Entry(id, artist.name, subtitle, coverTrackId = artist.coverTrackId)
            }
        children.values.flatten().forEach { entries[it.id] = it }
        searchableSongs = children[TRACKS].orEmpty().map {
            it to normalized("${it.title} ${it.subtitle} ${it.track?.album.orEmpty()}")
        }
        searchableArtists = children[ARTISTS].orEmpty().map {
            it to normalized(it.title)
        }
        searchableAlbums = children[ALBUMS].orEmpty().map {
            it to normalized("${it.title} ${it.subtitle}")
        }
        searchablePlaylists = children[PLAYLISTS].orEmpty().map {
            it to normalized(it.title)
        }
        children.toMap().forEach { (parent, rows) -> group(parent, rows) }
    }

    /**
     * Long alphabetical categories expose # / A–Z letter folders for fast letter scrolling
     * while driving; oversized single buckets subdivide into ranges <= [MAX_CHILDREN].
     */
    private fun group(parent: String, rows: List<Entry>) {
        if (parent.startsWith("auto:playlist:") || parent == FAVORITES) {
            browseChildren[parent] = rows
            return
        }
        if (parent in ALPHABETICAL_PARENTS && rows.size > LETTER_INDEX_THRESHOLD) {
            val byLetter = linkedMapOf<String, MutableList<Entry>>()
            for (row in rows) {
                val bucket = letterBucket(row.title)
                byLetter.getOrPut(bucket) { mutableListOf() }.add(row)
            }
            if (byLetter.size > 1) {
                browseChildren[parent] = byLetter.map { (letter, part) ->
                    val id = "auto:letter:${encode(parent)}:${encode(letter)}"
                    groupRanges(id, part)
                    Entry(id, letter, countLabel(parent, part.size)).also { entries[id] = it }
                }
                return
            }
        }
        groupRanges(parent, rows)
    }

    /** Hierarchical ranges work with legacy clients that never request another page. */
    private fun groupRanges(parent: String, rows: List<Entry>) {
        if (rows.size <= MAX_CHILDREN) {
            browseChildren[parent] = rows
            return
        }
        var span = MAX_CHILDREN
        while ((rows.size.toLong() + span - 1) / span > MAX_CHILDREN) span *= MAX_CHILDREN
        browseChildren[parent] = rows.chunked(span).mapIndexed { index, part ->
            val id = "auto:range:${encode(parent)}:$index"
            groupRanges(id, part)
            Entry(id, "${part.first().title} \u2013 ${part.last().title}").also { entries[id] = it }
        }
    }

    fun children(parent: String): List<Entry>? = browseChildren[parent]
    fun item(id: String): Entry? = entries[id]

    /** Only known playable IDs from this association can become playback items. */
    fun track(id: String): Track? = entries[id]?.track ?: snapshot.byId[id]

    fun search(query: String): List<Entry> {
        val words = wordsOf(query)
        if (words.isEmpty()) return emptyList()
        val exact = matchWords(words)
        if (exact.isNotEmpty()) return exact
        val filtered = words.filterNot { it in VOICE_STOPWORDS }
        if (filtered.isEmpty() || filtered == words) return emptyList()
        return matchWords(filtered)
    }

    private fun matchWords(words: List<String>): List<Entry> {
        val songs = searchableSongs.filter { (_, text) -> words.all(text::contains) }.map { it.first }
        val artists = searchableArtists.filter { (_, text) -> words.all(text::contains) }.map { it.first }
        val albums = searchableAlbums.filter { (_, text) -> words.all(text::contains) }.map { it.first }
        val playlists = searchablePlaylists.filter { (_, text) -> words.all(text::contains) }.map { it.first }
        return songs + artists + albums + playlists
    }

    /**
     * Resolves Android Auto / Google Assistant voice commands (both structured MediaStore extras
     * and natural phrases like "Bohemian Rhapsody by Queen" or "Play music").
     * Returns null when multiple tracks match ambiguously without a clear target.
     */
    fun resolveVoice(
        query: String,
        focus: String? = null,
        extraTitle: String? = null,
        extraArtist: String? = null,
        extraAlbum: String? = null,
        extraPlaylist: String? = null,
    ): Pair<List<Track>, Int>? {
        val cleanQuery = query.trim()
        val cleanTitle = extraTitle?.trim()?.takeIf { it.isNotEmpty() }
        val cleanArtist = extraArtist?.trim()?.takeIf { it.isNotEmpty() }
        val cleanAlbum = extraAlbum?.trim()?.takeIf { it.isNotEmpty() }
        val cleanPlaylist = extraPlaylist?.trim()?.takeIf { it.isNotEmpty() }
        val normQuery = normalized(cleanQuery)
        val strippedQuery = stripVoicePrefix(normQuery)

        // Favorites / Liked songs
        if (isFavoritesPhrase(cleanPlaylist?.let(::normalized) ?: strippedQuery)) {
            return playback(FAVORITES) ?: playback(TRACKS)
        }

        // Empty or generic "Play music" request
        if (cleanTitle == null && cleanArtist == null && cleanAlbum == null && cleanPlaylist == null &&
            (strippedQuery.isEmpty() || strippedQuery in GENERIC_PLAY_QUERIES)
        ) {
            return playback(FAVORITES) ?: playback(TRACKS)
        }

        // Structured focus / extra fields from Google Assistant
        when (focus) {
            FOCUS_ARTIST -> {
                findArtist(cleanArtist ?: cleanQuery)?.let { return playback(it.id) }
            }
            FOCUS_ALBUM -> {
                findAlbum(cleanAlbum ?: cleanQuery, cleanArtist)?.let { return playback(it.id) }
            }
            FOCUS_PLAYLIST -> {
                val target = cleanPlaylist ?: cleanQuery
                if (isFavoritesPhrase(normalized(target))) return playback(FAVORITES) ?: playback(TRACKS)
                findPlaylist(target)?.let { return playback(it.id) }
            }
            FOCUS_AUDIO -> {
                findSong(cleanTitle ?: cleanQuery, cleanArtist, cleanAlbum)?.let { return playback(it.id) }
            }
        }

        if (cleanTitle != null) {
            findSong(cleanTitle, cleanArtist, cleanAlbum)?.let { return playback(it.id) }
        }
        if (cleanPlaylist != null) {
            if (isFavoritesPhrase(normalized(cleanPlaylist))) return playback(FAVORITES) ?: playback(TRACKS)
            findPlaylist(cleanPlaylist)?.let { return playback(it.id) }
        }
        if (cleanAlbum != null) {
            findAlbum(cleanAlbum, cleanArtist)?.let { return playback(it.id) }
        }
        if (cleanArtist != null && cleanTitle == null && cleanAlbum == null) {
            findArtist(cleanArtist)?.let { return playback(it.id) }
        }

        if (cleanQuery.isEmpty()) return null

        val results = search(cleanQuery)
        if (results.isEmpty()) return null

        val exactSong = results.firstOrNull {
            it.track != null && normalized(it.title) == strippedQuery
        }
        if (exactSong != null) return playback(exactSong.id)

        val exactArtist = results.firstOrNull {
            it.id.startsWith("auto:artist:") && normalized(it.title) == strippedQuery
        }
        if (exactArtist != null) return playback(exactArtist.id)

        val exactAlbum = results.firstOrNull {
            it.id.startsWith("auto:album:") && normalized(it.title) == strippedQuery
        }
        if (exactAlbum != null) return playback(exactAlbum.id)

        val exactPlaylist = results.firstOrNull {
            it.id.startsWith("auto:playlist:") && normalized(it.title) == strippedQuery
        }
        if (exactPlaylist != null) return playback(exactPlaylist.id)

        if (results.size == 1) return playback(results.single().id)

        val tracks = results.filter { it.track != null }
        if (tracks.size == 1) return playback(tracks.single().id)

        if (tracks.isEmpty()) {
            val singleContainer = results.singleOrNull()
            if (singleContainer != null) return playback(singleContainer.id)
        }
        return null
    }

    private fun findSong(title: String, artist: String?, album: String?): Entry? {
        val titleNorm = normalized(title)
        val artistNorm = artist?.let(::normalized).orEmpty()
        val albumNorm = album?.let(::normalized).orEmpty()
        val titleWords = wordsOf(title)
        val artistWords = wordsOf(artist.orEmpty())
        val albumWords = wordsOf(album.orEmpty())
        val candidates = searchableSongs.map { it.first }
        if (titleNorm.isNotEmpty() && artistNorm.isNotEmpty()) {
            candidates.firstOrNull {
                normalized(it.title) == titleNorm && normalized(it.subtitle).contains(artistNorm)
            }?.let { return it }
        }
        if (titleNorm.isNotEmpty()) {
            val exactTitle = candidates.filter { normalized(it.title) == titleNorm }
            if (exactTitle.size == 1) return exactTitle.single()
            if (artistWords.isNotEmpty()) {
                exactTitle.firstOrNull { entry ->
                    val art = normalized(entry.subtitle)
                    artistWords.all(art::contains)
                }?.let { return it }
            }
        }
        if (titleWords.isEmpty()) return null
        val matched = candidates.filter { entry ->
            val t = normalized(entry.title)
            val a = normalized(entry.subtitle)
            val alb = normalized(entry.track?.album.orEmpty())
            titleWords.all(t::contains) &&
                (artistWords.isEmpty() || artistWords.all(a::contains)) &&
                (albumWords.isEmpty() || albumWords.all(alb::contains))
        }
        return matched.singleOrNull()
            ?: if (artistWords.isNotEmpty() || albumWords.isNotEmpty()) matched.firstOrNull() else null
    }

    private fun findArtist(name: String): Entry? {
        val target = stripVoicePrefix(normalized(name))
        if (target.isEmpty()) return null
        searchableArtists.firstOrNull { it.second == target }?.let { return it.first }
        val words = target.split(' ').filter(String::isNotBlank)
        val matched = searchableArtists.filter { (_, text) -> words.all(text::contains) }.map { it.first }
        return matched.singleOrNull() ?: matched.firstOrNull()
    }

    private fun findAlbum(title: String, artist: String?): Entry? {
        val target = stripVoicePrefix(normalized(title))
        if (target.isEmpty()) return null
        val artistWords = wordsOf(artist.orEmpty())
        val exact = searchableAlbums.filter { (entry, _) ->
            normalized(entry.title) == target &&
                (artistWords.isEmpty() || artistWords.all(normalized(entry.subtitle)::contains))
        }
        if (exact.isNotEmpty()) return exact.first().first
        val words = target.split(' ').filter(String::isNotBlank) + artistWords
        val matched = searchableAlbums.filter { (_, text) -> words.all(text::contains) }.map { it.first }
        return matched.singleOrNull() ?: matched.firstOrNull()
    }

    private fun findPlaylist(name: String): Entry? {
        val target = stripVoicePrefix(normalized(name))
        if (target.isEmpty()) return null
        searchablePlaylists.firstOrNull { it.second == target }?.let { return it.first }
        val words = target.split(' ').filter(String::isNotBlank)
        val matched = searchablePlaylists.filter { (_, text) -> words.all(text::contains) }.map { it.first }
        return matched.singleOrNull() ?: matched.firstOrNull()
    }

    /** Starting a row keeps the rest of that playlist/library in the shared player queue. */
    fun playback(id: String): Pair<List<Track>, Int>? {
        val entry = entries[id]
        if (entry?.track != null) {
            val (parent, index) = positions[id] ?: return null
            if (parent.startsWith("auto:album:")) {
                return listOf(entry.track) to 0
            }
            return children[parent].orEmpty().mapNotNull(Entry::track) to index
        }
        if (id.startsWith("auto:artist:")) {
            val tracks = artistTracks[id].orEmpty()
            if (tracks.isNotEmpty()) return tracks to 0
        }
        if (id.startsWith("auto:playlist:") ||
            id.startsWith("auto:album:") ||
            id.startsWith("auto:artist_songs:") ||
            id == FAVORITES ||
            id == TRACKS ||
            id == OFFLINE
        ) {
            val tracks = children[id].orEmpty().mapNotNull(Entry::track)
            if (tracks.isNotEmpty()) return tracks to 0
        }
        return snapshot.byId[id]?.let { listOf(it) to 0 }
    }

    private fun addTracks(
        parent: String,
        tracks: List<Track>,
        assignLetterGroup: Boolean = false,
    ) {
        children[parent] = tracks.mapIndexed { position, track ->
            val id = "auto:track:${encode(parent)}:${encode(track.id)}:$position"
            positions[id] = parent to position
            Entry(
                id = id,
                title = track.displayTitle,
                subtitle = track.displayArtist,
                track = track,
                coverTrackId = track.id.takeIf { track.hasCover },
                groupTitle = if (assignLetterGroup) letterBucket(track.displayTitle) else null,
            )
        }
    }

    companion object {
        const val MAX_CHILDREN = 100
        const val LETTER_INDEX_THRESHOLD = 30
        const val FOCUS_ARTIST = "vnd.android.cursor.item/artist"
        const val FOCUS_ALBUM = "vnd.android.cursor.item/album"
        const val FOCUS_PLAYLIST = "vnd.android.cursor.item/playlist"
        const val FOCUS_AUDIO = "vnd.android.cursor.item/audio"
        const val ROOT = "auto:root"
        const val PLAYLISTS = "auto:playlists"
        const val FAVORITES = "auto:favorites"
        const val ARTISTS = "auto:artists"
        const val ALBUMS = "auto:albums"
        const val TRACKS = "auto:tracks"
        const val OFFLINE = "auto:offline"
        val ROOTS = listOf(PLAYLISTS, ARTISTS, TRACKS, ALBUMS, FAVORITES, OFFLINE)
        private val ALPHABETICAL_PARENTS = setOf(TRACKS, ARTISTS, ALBUMS, PLAYLISTS, OFFLINE)
        private val MARKS = Regex("\\p{M}+")
        private val NON_ALNUM = Regex("[^\\p{L}\\p{Nd}]+")
        private val VOICE_STOPWORDS = setOf(
            "by",
            "from",
            "on",
            "the",
            "a",
            "an",
            "play",
            "song",
            "songs",
            "track",
            "tracks",
            "music",
            "album",
            "albums",
            "playlist",
            "playlists",
            "artist",
            "artists",
            "my",
            "some",
        )
        private val VOICE_PREFIXES = listOf(
            "play ",
            "songs by ",
            "music by ",
            "artist ",
            "album ",
            "playlist ",
            "song ",
            "track ",
            "my ",
        )
        private val GENERIC_PLAY_QUERIES = setOf(
            "music",
            "my music",
            "songs",
            "my songs",
            "library",
            "my library",
            "kord",
            "downtify",
            "anything",
            "something",
        )
        private val FAVORITES_PHRASES = setOf(
            "favorites",
            "my favorites",
            "favourite",
            "favourites",
            "my favourites",
            "liked",
            "liked songs",
            "my liked songs",
        )

        fun <T> page(items: List<T>, page: Int, size: Int): List<T> {
            if (page < 0 || size <= 0) return emptyList()
            val start = page.toLong() * size
            if (start >= items.size) return emptyList()
            return items.subList(start.toInt(), minOf(items.size.toLong(), start + size).toInt())
        }

        private fun countLabel(parent: String, count: Int): String = when (parent) {
            ARTISTS -> "$count ${if (count == 1) "artist" else "artists"}"
            ALBUMS -> "$count ${if (count == 1) "album" else "albums"}"
            PLAYLISTS -> "$count ${if (count == 1) "playlist" else "playlists"}"
            else -> "$count ${if (count == 1) "song" else "songs"}"
        }

        internal fun letterBucket(title: String): String {
            val norm = normalized(title)
            val first = norm.firstOrNull() ?: return "#"
            return if (first in 'a'..'z') first.uppercaseChar().toString() else "#"
        }

        private fun letterSortKey(title: String): Int {
            val norm = normalized(title)
            val first = norm.firstOrNull() ?: return 0
            return if (first in 'a'..'z') (first - 'a') + 1 else 0
        }

        private fun isFavoritesPhrase(norm: String): Boolean = norm in FAVORITES_PHRASES

        private fun stripVoicePrefix(norm: String): String {
            var current = norm
            var changed = true
            while (changed) {
                changed = false
                for (prefix in VOICE_PREFIXES) {
                    if (current.startsWith(prefix)) {
                        current = current.removePrefix(prefix).trim()
                        changed = true
                    }
                }
            }
            return current
        }

        private fun wordsOf(value: String): List<String> =
            normalized(value).split(' ').filter(String::isNotBlank)

        private fun folder(type: String, key: String): String = "auto:$type:${encode(key)}"
        private fun encode(value: String): String = Base64.getUrlEncoder().withoutPadding()
            .encodeToString(value.toByteArray(Charsets.UTF_8))

        private fun normalized(value: String): String = Normalizer.normalize(value, Normalizer.Form.NFD)
            .replace(MARKS, "")
            .lowercase(Locale.ROOT)
            .replace(NON_ALNUM, " ")
            .trim()
    }
}
