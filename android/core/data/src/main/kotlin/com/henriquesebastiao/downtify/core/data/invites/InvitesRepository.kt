package com.henriquesebastiao.downtify.core.data.invites

import android.util.Log
import com.henriquesebastiao.downtify.core.data.di.ApplicationScope
import com.henriquesebastiao.downtify.core.model.BlendInvite
import com.henriquesebastiao.downtify.core.model.InvitePreferences
import com.henriquesebastiao.downtify.core.model.InviteUserSummary
import com.henriquesebastiao.downtify.core.model.UserProfile
import com.henriquesebastiao.downtify.core.network.ApiFactory
import com.henriquesebastiao.downtify.core.network.DowntifyApi
import com.henriquesebastiao.downtify.core.network.HttpErrors
import com.henriquesebastiao.downtify.core.network.InvitesApi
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
import kotlinx.coroutines.flow.stateIn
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

    private fun mainApi(): DowntifyApi? = sessions.current?.baseUrl?.let(apis::create)

    private fun invitesApi(): InvitesApi? = sessions.current?.baseUrl?.let(apis::createInvites)

    suspend fun refresh() {
        refreshProfile()
        refreshInvites()
    }

    suspend fun refreshProfile() {
        val api = mainApi() ?: return
        try {
            val me = api.me()
            me.user?.let { mutableProfile.value = it.toProfile() }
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

    suspend fun loadPeers() {
        val api = invitesApi() ?: return
        try {
            mutablePeers.value = api.listPeers().peers.map { it.toModel() }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Could not load invite peers", e)
        }
    }

    suspend fun uploadAvatar(bytes: ByteArray, mimeType: String): Result<UserProfile> {
        val api = invitesApi() ?: return Result.failure(IllegalStateException("Not paired"))
        return try {
            val body = bytes.toRequestBody(mimeType.toMediaTypeOrNull())
            val user = api.uploadMyAvatar(body).user?.toProfile()
                ?: return Result.failure(IllegalStateException("Missing user response"))
            mutableProfile.value = user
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
            api.deleteMyAvatar().user?.toProfile()?.let { mutableProfile.value = it }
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

    suspend fun sendInvite(recipientId: Int, title: String, message: String): Result<BlendInvite> {
        val api = invitesApi() ?: return Result.failure(IllegalStateException("Not paired"))
        return try {
            val created = api.sendInvite(
                SendInviteRequestDto(
                    recipientId = recipientId,
                    title = title.trim(),
                    message = message.trim(),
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

    suspend fun respond(inviteId: Int, accept: Boolean): Boolean {
        val api = invitesApi() ?: return false
        return try {
            api.respondInvite(inviteId, RespondInviteRequestDto(if (accept) "accept" else "decline"))
            refreshInvites()
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Could not respond to invite", e)
            false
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
    }
}
