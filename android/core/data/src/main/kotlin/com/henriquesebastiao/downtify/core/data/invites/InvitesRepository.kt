package com.henriquesebastiao.downtify.core.data.invites

import android.util.Log
import com.henriquesebastiao.downtify.core.data.di.ApplicationScope
import com.henriquesebastiao.downtify.core.model.BlendInvite
import com.henriquesebastiao.downtify.core.model.BlendPlaylist
import com.henriquesebastiao.downtify.core.model.InvitePreferences
import com.henriquesebastiao.downtify.core.model.InviteUserSummary
import com.henriquesebastiao.downtify.core.model.UserProfile
import com.henriquesebastiao.downtify.core.network.ApiFactory
import com.henriquesebastiao.downtify.core.network.DowntifyApi
import com.henriquesebastiao.downtify.core.network.HttpErrors
import com.henriquesebastiao.downtify.core.network.InvitesApi
import com.henriquesebastiao.downtify.core.network.dto.CreateBlendInviteLinkRequestDto
import com.henriquesebastiao.downtify.core.network.dto.JoinBlendLinkRequestDto
import com.henriquesebastiao.downtify.core.network.dto.RenameBlendRequestDto
import com.henriquesebastiao.downtify.core.network.dto.RespondInviteRequestDto
import com.henriquesebastiao.downtify.core.network.dto.SendInviteRequestDto
import com.henriquesebastiao.downtify.core.network.dto.UserPreferencesDto
import com.henriquesebastiao.downtify.core.network.session.SessionStore
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.HttpException

/**
 * Owns the signed-in user's profile photo state, Blend invite inbox/outbox, and invite preferences.
 */
@Singleton
class InvitesRepository @Inject constructor(
    private val sessions: SessionStore,
    private val apis: ApiFactory,
    @ApplicationScope scope: CoroutineScope,
) {
    private val mutableProfile = MutableStateFlow<UserProfile?>(null)
    val profile: StateFlow<UserProfile?> = mutableProfile.asStateFlow()

    private val mutablePreferences = MutableStateFlow(InvitePreferences())
    val preferences: StateFlow<InvitePreferences> = mutablePreferences.asStateFlow()

    private val mutableIncoming = MutableStateFlow<List<BlendInvite>>(emptyList())
    val incoming: StateFlow<List<BlendInvite>> = mutableIncoming.asStateFlow()

    private val mutableOutgoing = MutableStateFlow<List<BlendInvite>>(emptyList())
    val outgoing: StateFlow<List<BlendInvite>> = mutableOutgoing.asStateFlow()

    private val mutablePeers = MutableStateFlow<List<InviteUserSummary>>(emptyList())
    val peers: StateFlow<List<InviteUserSummary>> = mutablePeers.asStateFlow()

    private val mutableBlends = MutableStateFlow<List<BlendPlaylist>>(emptyList())
    val blends: StateFlow<List<BlendPlaylist>> = mutableBlends.asStateFlow()

    private val mutableBlendDetails = MutableStateFlow<Map<String, BlendPlaylist>>(emptyMap())
    val blendDetails: StateFlow<Map<String, BlendPlaylist>> = mutableBlendDetails.asStateFlow()

    private val mutableUnreadCount = MutableStateFlow(0)
    val unreadCount: StateFlow<Int> = mutableUnreadCount.asStateFlow()

    private val mutablePendingCount = MutableStateFlow(0)
    val pendingCount: StateFlow<Int> = mutablePendingCount.asStateFlow()

    val badgeCount: StateFlow<Int> = combine(
        mutablePreferences,
        mutableUnreadCount,
        mutablePendingCount,
    ) { prefs, unread, pending ->
        prefs.badgeCount(unread, pending)
    }.stateIn(scope, SharingStarted.Eagerly, 0)

    init {
        scope.launch {
            var lastToken: String? = null
            sessions.session.distinctUntilChangedBy { it?.token }.collect { active ->
                val nextToken = active?.token
                if (lastToken != null && lastToken != nextToken) {
                    mutableProfile.value = null
                    mutableIncoming.value = emptyList()
                    mutableOutgoing.value = emptyList()
                    mutablePeers.value = emptyList()
                    mutableBlends.value = emptyList()
                    mutableBlendDetails.value = emptyMap()
                    mutableUnreadCount.value = 0
                    mutablePendingCount.value = 0
                }
                lastToken = nextToken
                if (active != null) {
                    refresh()
                }
            }
        }
    }

    private fun syncSessionProfile(profile: UserProfile) {
        sessions.update { current ->
            current.copy(
                userId = if (profile.id > 0) profile.id else current.userId,
                username = profile.username.ifBlank { current.username },
                displayName = profile.displayName,
                hasAvatar = profile.hasAvatar,
                avatarVersion = profile.avatarVersion,
            )
        }
    }

    private fun mainApi(): DowntifyApi? = sessions.current?.baseUrl?.let(apis::create)

    private fun invitesApi(): InvitesApi? = sessions.current?.baseUrl?.let(apis::createInvites)

    suspend fun refresh() {
        refreshProfile()
        refreshInvitesAndBlends()
    }

    suspend fun refreshInvitesAndBlends() {
        refreshInvites()
        refreshBlends()
    }

    suspend fun refreshProfile() {
        val api = mainApi() ?: return
        try {
            val me = api.me()
            me.user?.toProfile()?.let { profile ->
                mutableProfile.value = profile
                syncSessionProfile(profile)
            }
            mutablePreferences.value = me.preferences.toInvitePreferences()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Could not refresh profile", e)
        }
    }

    suspend fun refreshInvites() {
        val api = invitesApi() ?: return
        try {
            val res = api.listMyInvites()
            mutableIncoming.value = res.incoming.map { it.toModel() }
            mutableOutgoing.value = res.outgoing.map { it.toModel() }
            mutableUnreadCount.value = res.unreadCount
            mutablePendingCount.value = res.pendingCount
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Could not refresh invites", e)
        }
    }

    suspend fun refreshBlends() {
        val api = invitesApi() ?: return
        try {
            val items = api.listBlends().blends.map { it.toModel() }
            mutableBlends.value = items
            val next = mutableBlendDetails.value.toMutableMap()
            items.forEach { summary ->
                val prev = next[summary.id]
                next[summary.id] = if (prev != null && summary.trackAttributions.isEmpty()) {
                    summary.copy(trackAttributions = prev.trackAttributions)
                } else {
                    summary
                }
            }
            mutableBlendDetails.value = next
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Could not refresh blends", e)
        }
    }

    suspend fun loadBlendDetail(blendId: String): BlendPlaylist? {
        if (blendId.isBlank()) return null
        val api = invitesApi() ?: return mutableBlendDetails.value[blendId]
        return try {
            val detail = api.getBlend(blendId).blend?.toModel()
            if (detail != null) {
                mutableBlendDetails.value = mutableBlendDetails.value + (detail.id to detail)
            }
            detail ?: mutableBlendDetails.value[blendId]
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Could not load blend detail $blendId", e)
            mutableBlendDetails.value[blendId]
        }
    }

    suspend fun refreshBlendMix(blendId: String): Result<BlendPlaylist> {
        val api = invitesApi() ?: return Result.failure(IllegalStateException("Not paired"))
        return try {
            val detail = api.refreshBlend(blendId).blend?.toModel()
                ?: return Result.failure(IllegalStateException("Blend not returned"))
            mutableBlendDetails.value = mutableBlendDetails.value + (detail.id to detail)
            refreshBlends()
            Result.success(detail)
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpException) {
            Result.failure(IllegalArgumentException(HttpErrors.detail(e) ?: "Could not refresh Blend"))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun renameBlend(blendId: String, newName: String): Result<BlendPlaylist> {
        val api = invitesApi() ?: return Result.failure(IllegalStateException("Not paired"))
        return try {
            val detail = api.renameBlend(blendId, RenameBlendRequestDto(newName.trim())).blend?.toModel()
                ?: return Result.failure(IllegalStateException("Blend not returned"))
            mutableBlendDetails.value = mutableBlendDetails.value + (detail.id to detail)
            refreshBlends()
            Result.success(detail)
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpException) {
            Result.failure(IllegalArgumentException(HttpErrors.detail(e) ?: "Could not rename Blend"))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun leaveBlend(blendId: String): Boolean {
        val api = invitesApi() ?: return false
        return try {
            api.leaveBlend(blendId)
            mutableBlendDetails.value = mutableBlendDetails.value - blendId
            refreshBlends()
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Could not leave blend $blendId", e)
            false
        }
    }

    suspend fun createInviteLink(blendId: String? = null, title: String? = null): Result<String> {
        val base = sessions.current?.baseUrl?.trimEnd('/')
            ?: return Result.failure(IllegalStateException("Not paired"))
        val api = invitesApi() ?: return Result.failure(IllegalStateException("Not paired"))
        return try {
            val link = api.createBlendInviteLink(
                CreateBlendInviteLinkRequestDto(
                    blendId = blendId?.takeIf { it.isNotBlank() },
                    title = title?.trim()?.takeIf { it.isNotBlank() },
                ),
            ).link ?: return Result.failure(IllegalStateException("Invite link not returned"))
            val path = link.joinPath.ifBlank { "/?blend_join=${link.token}" }
            Result.success("$base$path")
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpException) {
            Result.failure(IllegalArgumentException(HttpErrors.detail(e) ?: "Could not create link"))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun joinByInviteLink(tokenOrUrl: String): Result<BlendPlaylist> {
        val api = invitesApi() ?: return Result.failure(IllegalStateException("Not paired"))
        return try {
            val joined = api.joinBlendInviteLink(JoinBlendLinkRequestDto(tokenOrUrl.trim())).blend?.toModel()
                ?: return Result.failure(IllegalStateException("Blend not returned"))
            mutableBlendDetails.value = mutableBlendDetails.value + (joined.id to joined)
            refreshBlends()
            Result.success(joined)
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpException) {
            Result.failure(IllegalArgumentException(HttpErrors.detail(e) ?: "Could not join Blend"))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun searchPeers(query: String): List<InviteUserSummary> {
        val clean = query.trim().trimStart('@').trim()
        if (clean.length < MIN_PEER_QUERY_LENGTH || clean.count { it.isLetterOrDigit() } < MIN_PEER_QUERY_LENGTH) {
            mutablePeers.value = emptyList()
            return emptyList()
        }
        val api = invitesApi() ?: return emptyList()
        return try {
            val found = api.listPeers(clean).peers.map { it.toModel() }
            mutablePeers.value = found
            found
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Could not search invite peers", e)
            mutablePeers.value = emptyList()
            emptyList()
        }
    }

    fun clearPeers() {
        mutablePeers.value = emptyList()
    }

    suspend fun loadPeers() {
        clearPeers()
    }

    suspend fun uploadAvatar(bytes: ByteArray, mimeType: String): Result<UserProfile> {
        val api = invitesApi() ?: return Result.failure(IllegalStateException("Not paired"))
        return try {
            val body = bytes.toRequestBody(mimeType.toMediaTypeOrNull())
            val user = api.uploadMyAvatar(body).user?.toProfile()
                ?: return Result.failure(IllegalStateException("Missing user response"))
            mutableProfile.value = user
            syncSessionProfile(user)
            Result.success(user)
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpException) {
            Result.failure(IllegalArgumentException(HttpErrors.detail(e) ?: "Upload failed"))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteAvatar(): Boolean {
        val api = invitesApi() ?: return false
        return try {
            api.deleteMyAvatar().user?.toProfile()?.let { profile ->
                mutableProfile.value = profile
                syncSessionProfile(profile)
            }
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Could not delete avatar", e)
            false
        }
    }

    suspend fun markAllRead() {
        if (mutableUnreadCount.value <= 0) return
        val api = invitesApi() ?: return
        try {
            val res = api.markRead()
            mutableUnreadCount.value = res.unreadCount
            mutableIncoming.value = mutableIncoming.value.map { it.copy(unread = false) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Could not mark invites read", e)
        }
    }

    suspend fun sendInvite(
        recipientId: Int? = null,
        title: String,
        message: String,
        blendId: String? = null,
        username: String? = null,
    ): Result<BlendInvite> {
        val api = invitesApi() ?: return Result.failure(IllegalStateException("Not paired"))
        val cleanUsername = username?.trim()?.trimStart('@')?.trim()?.takeIf { it.isNotEmpty() }
        return try {
            val created = api.sendInvite(
                SendInviteRequestDto(
                    recipientId = recipientId?.takeIf { it > 0 },
                    username = if (recipientId != null && recipientId > 0) null else cleanUsername,
                    title = title.trim(),
                    message = message.trim(),
                    blendId = blendId?.takeIf { it.isNotBlank() },
                ),
            ).invite?.toModel() ?: return Result.failure(IllegalStateException("Invite not returned"))
            refreshInvites()
            Result.success(created)
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpException) {
            Result.failure(IllegalArgumentException(HttpErrors.detail(e) ?: "Could not send invite"))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun respond(inviteId: Int, accept: Boolean): BlendPlaylist? {
        val api = invitesApi() ?: return null
        return try {
            val res = api.respondInvite(
                inviteId,
                RespondInviteRequestDto(if (accept) "accept" else "decline"),
            )
            val createdBlend = res.blend?.toModel()
            if (createdBlend != null) {
                mutableBlendDetails.value = mutableBlendDetails.value + (createdBlend.id to createdBlend)
            }
            refreshInvitesAndBlends()
            createdBlend
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Could not respond to invite", e)
            null
        }
    }

    suspend fun deleteInvite(inviteId: Int): Boolean {
        val api = invitesApi() ?: return false
        return try {
            api.deleteInvite(inviteId)
            refreshInvites()
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Could not delete invite", e)
            false
        }
    }

    suspend fun updatePreferences(next: InvitePreferences): Boolean {
        val api = mainApi() ?: return false
        val previous = mutablePreferences.value
        mutablePreferences.value = next
        return try {
            api.setMyPreferences(
                UserPreferencesDto(
                    allowBlendInvites = next.allowBlendInvites,
                    inviteNotifications = next.inviteNotifications,
                    blendAutoAddLibrary = next.blendAutoAddLibrary,
                    blendShareListeningActivity = next.blendShareListeningActivity,
                ),
            )
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            mutablePreferences.value = previous
            Log.w(TAG, "Could not update invite preferences", e)
            false
        }
    }

    private companion object {
        const val TAG = "InvitesRepository"
        const val MIN_PEER_QUERY_LENGTH = 2
    }
}
