package com.henriquesebastiao.downtify.feature.invites

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.henriquesebastiao.downtify.core.data.invites.InvitesRepository
import com.henriquesebastiao.downtify.core.data.library.LibraryRepository
import com.henriquesebastiao.downtify.core.model.BlendInvite
import com.henriquesebastiao.downtify.core.model.BlendPlaylist
import com.henriquesebastiao.downtify.core.model.InvitePreferences
import com.henriquesebastiao.downtify.core.model.InviteUserSummary
import com.henriquesebastiao.downtify.core.model.UserProfile
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class InvitesUiState(
    val profile: UserProfile? = null,
    val preferences: InvitePreferences = InvitePreferences(),
    val blends: List<BlendPlaylist> = emptyList(),
    val incoming: List<BlendInvite> = emptyList(),
    val outgoing: List<BlendInvite> = emptyList(),
    val peers: List<InviteUserSummary> = emptyList(),
    val unreadCount: Int = 0,
    val selectedPeer: InviteUserSummary? = null,
    val uploadingPhoto: Boolean = false,
    val sendingInvite: Boolean = false,
    val busyInviteId: Int = 0,
    val storyBlend: BlendPlaylist? = null,
    val invitingToBlend: BlendPlaylist? = null,
    val errorMessage: String? = null,
)

/** An account's profile photo, Blend invitations, and active Duo/Group Blends. */
@Suppress("TooManyFunctions")
@HiltViewModel
class InvitesViewModel @Inject constructor(
    private val invites: InvitesRepository,
    private val library: LibraryRepository,
) : ViewModel() {

    var recipientQuery by mutableStateOf("")
        private set

    var blendTitle by mutableStateOf("")
        private set

    var inviteMessage by mutableStateOf("")
        private set

    var joinLinkText by mutableStateOf("")
        private set

    private var peerSearchJob: Job? = null
    private val selectedPeer = MutableStateFlow<InviteUserSummary?>(null)
    private val uploadingPhoto = MutableStateFlow(false)
    private val sendingInvite = MutableStateFlow(false)
    private val busyInviteId = MutableStateFlow(0)
    private val storyBlendId = MutableStateFlow<String?>(null)
    private val invitingToBlend = MutableStateFlow<BlendPlaylist?>(null)
    private val errorMessage = MutableStateFlow<String?>(null)

    val uiState: StateFlow<InvitesUiState> = combine(
        combine(invites.profile, invites.preferences, invites.unreadCount, ::Triple),
        combine(invites.incoming, invites.outgoing, invites.peers, ::Triple),
        combine(invites.blends, invites.blendDetails, storyBlendId, ::Triple),
        combine(selectedPeer, uploadingPhoto, sendingInvite, ::Triple),
        combine(busyInviteId, invitingToBlend, errorMessage, ::Triple),
    ) { profileGroup, inviteGroup, blendGroup, formGroup, statusGroup ->
        val (profile, prefs, unread) = profileGroup
        val (incoming, outgoing, peers) = inviteGroup
        val (blends, details, storyId) = blendGroup
        val (chosenPeer, uploading, sending) = formGroup
        val (busyId, inviteBlend, error) = statusGroup
        val resolvedStory = storyId?.let { id ->
            details[id] ?: blends.firstOrNull { it.id == id }
        }
        InvitesUiState(
            profile = profile,
            preferences = prefs,
            blends = blends,
            incoming = incoming,
            outgoing = outgoing,
            peers = peers,
            unreadCount = unread,
            selectedPeer = chosenPeer,
            uploadingPhoto = uploading,
            sendingInvite = sending,
            busyInviteId = busyId,
            storyBlend = resolvedStory,
            invitingToBlend = inviteBlend,
            errorMessage = error,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), InvitesUiState())

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            invites.clearPeers()
            invites.refresh()
            if (invites.unreadCount.value > 0) {
                invites.markAllRead()
            }
        }
    }

    fun onRecipientQueryChange(value: String) {
        recipientQuery = value
        errorMessage.value = null
        val clean = value.trim().trimStart('@').trim()
        val current = selectedPeer.value
        if (current != null && !clean.equals(current.username, ignoreCase = true)) {
            selectedPeer.value = null
        }
        peerSearchJob?.cancel()
        if (clean.length < 2 || clean.count { it.isLetterOrDigit() } < 2) {
            invites.clearPeers()
            return
        }
        peerSearchJob = viewModelScope.launch {
            delay(SEARCH_DEBOUNCE_MS)
            invites.searchPeers(clean)
        }
    }

    fun searchPeers(query: String) {
        peerSearchJob?.cancel()
        val clean = query.trim().trimStart('@').trim()
        if (clean.length < 2 || clean.count { it.isLetterOrDigit() } < 2) {
            invites.clearPeers()
            return
        }
        peerSearchJob = viewModelScope.launch {
            invites.searchPeers(clean)
        }
    }

    fun selectPeer(peer: InviteUserSummary?) {
        selectedPeer.value = peer
        recipientQuery = if (peer != null) "@${peer.username}" else ""
        errorMessage.value = null
        peerSearchJob?.cancel()
        invites.clearPeers()
    }

    fun onBlendTitleChange(value: String) {
        blendTitle = value
    }

    fun onInviteMessageChange(value: String) {
        inviteMessage = value
    }

    fun onJoinLinkChange(value: String) {
        joinLinkText = value
    }

    fun markAllRead() {
        viewModelScope.launch { invites.markAllRead() }
    }

    fun uploadPhoto(bytes: ByteArray, mimeType: String) {
        if (uploadingPhoto.value) return
        uploadingPhoto.value = true
        errorMessage.value = null
        viewModelScope.launch {
            try {
                invites.uploadAvatar(bytes, mimeType).onFailure { err ->
                    errorMessage.value = err.message
                }
            } finally {
                uploadingPhoto.value = false
            }
        }
    }

    fun removePhoto() {
        if (uploadingPhoto.value) return
        uploadingPhoto.value = true
        viewModelScope.launch {
            try {
                invites.deleteAvatar()
            } finally {
                uploadingPhoto.value = false
            }
        }
    }

    fun sendInvite() {
        val chosen = selectedPeer.value
        val cleanUsername = recipientQuery.trim().trimStart('@').trim()
        if (chosen == null && cleanUsername.length < 2) return
        if (sendingInvite.value) return
        sendingInvite.value = true
        errorMessage.value = null
        viewModelScope.launch {
            try {
                invites.sendInvite(
                    recipientId = chosen?.id,
                    username = cleanUsername,
                    title = blendTitle,
                    message = inviteMessage,
                ).onSuccess {
                    blendTitle = ""
                    inviteMessage = ""
                    recipientQuery = ""
                    selectedPeer.value = null
                    invites.clearPeers()
                }.onFailure { err ->
                    errorMessage.value = err.message
                }
            } finally {
                sendingInvite.value = false
            }
        }
    }

    fun respond(inviteId: Int, accept: Boolean) {
        busyInviteId.value = inviteId
        viewModelScope.launch {
            try {
                val created = invites.respond(inviteId, accept)
                if (accept) {
                    library.sync(refresh = false)
                    if (created != null) {
                        storyBlendId.value = created.id
                        invites.loadBlendDetail(created.id)
                    }
                }
            } finally {
                busyInviteId.value = 0
            }
        }
    }

    fun setStoryBlend(blend: BlendPlaylist?) {
        storyBlendId.value = blend?.id
        if (blend != null) {
            viewModelScope.launch { invites.loadBlendDetail(blend.id) }
        }
    }

    fun setInviteToBlend(blend: BlendPlaylist?) {
        errorMessage.value = null
        invitingToBlend.value = blend
        invites.clearPeers()
    }

    fun sendInviteToBlend(peerId: Int?, username: String, message: String) {
        val target = invitingToBlend.value ?: return
        if (sendingInvite.value) return
        sendingInvite.value = true
        errorMessage.value = null
        viewModelScope.launch {
            try {
                invites.sendInvite(
                    recipientId = peerId,
                    username = username,
                    title = target.name,
                    message = message,
                    blendId = target.id,
                ).onSuccess {
                    invitingToBlend.value = null
                    invites.clearPeers()
                }.onFailure { err ->
                    errorMessage.value = err.message
                }
            } finally {
                sendingInvite.value = false
            }
        }
    }

    fun leaveBlend(blendId: String) {
        viewModelScope.launch {
            if (invites.leaveBlend(blendId)) {
                if (storyBlendId.value == blendId) storyBlendId.value = null
                library.sync(refresh = false)
            }
        }
    }

    fun createShareableLink(blendId: String? = null, onLinkReady: (String) -> Unit) {
        errorMessage.value = null
        viewModelScope.launch {
            invites.createInviteLink(blendId = blendId, title = blendTitle)
                .onSuccess(onLinkReady)
                .onFailure { err -> errorMessage.value = err.message }
        }
    }

    fun joinByLink() {
        val raw = joinLinkText.trim()
        if (raw.isBlank() || sendingInvite.value) return
        sendingInvite.value = true
        errorMessage.value = null
        viewModelScope.launch {
            try {
                invites.joinByInviteLink(raw)
                    .onSuccess { joined ->
                        joinLinkText = ""
                        library.sync(refresh = false)
                        storyBlendId.value = joined.id
                    }
                    .onFailure { err -> errorMessage.value = err.message }
            } finally {
                sendingInvite.value = false
            }
        }
    }

    fun deleteInvite(inviteId: Int) {
        busyInviteId.value = inviteId
        viewModelScope.launch {
            try {
                invites.deleteInvite(inviteId)
            } finally {
                busyInviteId.value = 0
            }
        }
    }

    fun setAllowBlendInvites(allow: String) {
        viewModelScope.launch {
            invites.updatePreferences(uiState.value.preferences.copy(allowBlendInvites = allow))
        }
    }

    fun setInviteNotifications(enabled: Boolean) {
        viewModelScope.launch {
            invites.updatePreferences(uiState.value.preferences.copy(inviteNotifications = enabled))
        }
    }

    fun setAutoAddLibrary(enabled: Boolean) {
        viewModelScope.launch {
            invites.updatePreferences(uiState.value.preferences.copy(blendAutoAddLibrary = enabled))
        }
    }

    fun setShareListening(enabled: Boolean) {
        viewModelScope.launch {
            invites.updatePreferences(uiState.value.preferences.copy(blendShareListeningActivity = enabled))
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
        const val SEARCH_DEBOUNCE_MS = 220L
    }
}
