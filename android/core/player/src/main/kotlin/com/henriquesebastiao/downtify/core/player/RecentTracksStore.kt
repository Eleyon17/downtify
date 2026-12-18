package com.henriquesebastiao.downtify.core.player

import android.content.Context
import com.henriquesebastiao.downtify.core.data.di.ApplicationScope
import com.henriquesebastiao.downtify.core.data.playback.playbackOwner
import com.henriquesebastiao.downtify.core.model.EpisodeIds
import com.henriquesebastiao.downtify.core.model.StreamIds
import com.henriquesebastiao.downtify.core.network.session.SessionStore
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Persisted history of recently played library track IDs for the current server.
 * Shared between [PlaybackService] (background / Android Auto / lock-screen transitions)
 * and [PlayerController] (UI-initiated plays) so every played song is recorded.
 */
@Singleton
class RecentTracksStore @Inject constructor(
    @ApplicationContext private val context: Context,
    private val sessions: SessionStore,
    @ApplicationScope private val scope: CoroutineScope,
) {
    private val prefs by lazy {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }
    private val mutableIds = MutableStateFlow<List<String>>(emptyList())
    @Volatile private var activeOwner: String? = null

    val recentTrackIds: StateFlow<List<String>> = mutableIds.asStateFlow()

    init {
        scope.launch {
            sessions.session.collect { session ->
                val owner = session?.playbackOwner
                val previousOwner = activeOwner
                activeOwner = owner
                if (owner == null) {
                    mutableIds.value = emptyList()
                    return@collect
                }
                val fromDisk = withContext(Dispatchers.IO) { load(owner) }
                // Merge any tracks recorded in-memory for the same owner before disk load finished.
                val pending = if (previousOwner == owner || previousOwner == null) mutableIds.value else emptyList()
                val merged = mergeOrdered(pending, fromDisk)
                mutableIds.value = merged
                if (pending.isNotEmpty() && merged != fromDisk) {
                    launch(Dispatchers.IO) { save(owner, merged) }
                }
            }
        }
    }

    fun record(trackId: String) {
        if (trackId.isBlank() || StreamIds.isStream(trackId) || EpisodeIds.isEpisode(trackId)) return
        val owner = sessions.current?.playbackOwner ?: activeOwner ?: return
        activeOwner = owner
        val prev = mutableIds.value
        if (prev.firstOrNull() == trackId) return
        val updated = (listOf(trackId) + prev).take(LIMIT)
        mutableIds.value = updated
        scope.launch(Dispatchers.IO) {
            save(owner, updated)
        }
    }

    private fun mergeOrdered(head: List<String>, tail: List<String>): List<String> {
        if (head.isEmpty()) return tail.take(LIMIT)
        val out = ArrayList<String>(LIMIT)
        fun append(id: String) {
            if (id.isBlank() || out.size >= LIMIT) return
            if (out.lastOrNull() == id) return
            out += id
        }
        head.forEach(::append)
        tail.forEach(::append)
        return out
    }

    private fun load(owner: String): List<String> =
        prefs.getString(owner, null)
            ?.split(SEP)
            ?.filter { it.isNotBlank() }
            ?.take(LIMIT)
            .orEmpty()

    private fun save(owner: String, ids: List<String>) {
        prefs.edit().putString(owner, ids.joinToString(SEP)).apply()
    }

    private companion object {
        const val PREFS_NAME = "downtify_recent_tracks"
        const val SEP = "\n"
        const val LIMIT = 100
    }
}
