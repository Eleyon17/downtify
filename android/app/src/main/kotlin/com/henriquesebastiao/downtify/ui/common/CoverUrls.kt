package com.henriquesebastiao.downtify.ui.common

import androidx.compose.runtime.Stable
import androidx.compose.runtime.staticCompositionLocalOf
import com.henriquesebastiao.downtify.core.model.Playlist
import com.henriquesebastiao.downtify.core.network.ServerUrls

/** Builds cover URLs on the paired server. Previews get one that returns null (placeholders). */
@Stable
class CoverUrls(private val baseUrl: String?) {
    /** `/api/v1/tracks/{id}/cover?size=` — 150 or 300 in lists, 600 or full (null) in Now Playing. */
    fun track(trackId: String?, size: Int? = ServerUrls.COVER_MEDIUM): String? =
        if (baseUrl == null || trackId == null) null else ServerUrls.cover(baseUrl, trackId, size)

    /** A playlist's own cover when the server has one, else [fallbackTrackId]'s. */
    fun playlist(playlist: Playlist, fallbackTrackId: String?, size: Int = ServerUrls.COVER_MEDIUM): String? = when {
        baseUrl == null -> null
        playlist.cover.isNotBlank() -> ServerUrls.playlistCover(baseUrl, playlist.cover)
        else -> track(fallbackTrackId, size)
    }

    /** `/api/artists/photo-proxy?name=` — high-res artist photo with server caching. */
    fun artistPhoto(name: String): String? =
        if (baseUrl == null || name.isBlank()) null else ServerUrls.artistPhoto(baseUrl, name)

    /** `/api/v1/users/{id}/avatar?v=` — signed-in user or invite peer profile photo. */
    fun userAvatar(userId: Int, hasAvatar: Boolean, version: String = ""): String? =
        if (baseUrl == null || userId <= 0 || !hasAvatar) null else ServerUrls.userAvatar(baseUrl, userId, version)

    /** Resolves a server-relative path like `/cover?file=...` against [baseUrl], leaving full URLs as-is. */
    fun resolve(url: String?): String? = when {
        url.isNullOrBlank() -> null
        url.startsWith("http://") || url.startsWith("https://") -> url
        url.startsWith("/") && baseUrl != null -> baseUrl.trimEnd('/') + url
        else -> url
    }

    companion object {
        val None = CoverUrls(null)
    }
}

val LocalCoverUrls = staticCompositionLocalOf { CoverUrls.None }
