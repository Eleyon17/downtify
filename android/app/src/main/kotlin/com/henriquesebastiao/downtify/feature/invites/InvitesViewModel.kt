package com.henriquesebastiao.downtify.feature.invites

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.henriquesebastiao.downtify.core.data.invites.InvitesRepository
import com.henriquesebastiao.downtify.core.model.BlendInvite
import com.henriquesebastiao.downtify.core.model.InvitePreferences
import com.henriquesebastiao.downtify.core.model.InviteUserSummary
import com.henriquesebastiao.downtify.core.model.UserProfile
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class InvitesUiState(
    val profile: UserProfile? = null,
    val preferences: InvitePreferences = InvitePreferences(),
    val incoming: List<BlendInvite> = emptyList(),
    val outgoing: List<BlendInvite> = emptyList(),
    val peers: List<InviteUserSummary> = emptyList(),
    val unreadCount: Int = 0,
    val selectedPeerId: Int? = null,
    val uploadingPhoto: Boolean = false,
    val sendingInvite: Boolean = false,
    val busyInviteId: Int = 0,
    val errorMessage: String? = null,
)

@HiltViewModel
class InvitesViewModel @Inject constructor(
    private val invites: InvitesRepository,
) : ViewModel() {

    var blendTitle by mutableStateOf("")
        private set

    var inviteMessage by mutableStateOf("")
        private set

    private val selectedPeerId = MutableStateFlow<Int?>(null)
    private val uploadingPhoto = MutableStateFlow(false)
    private val sendingInvite = MutableStateFlow(false)
    private val busyInviteId = MutableStateFlow(0)
    private val errorMessage = MutableStateFlow<String?>(null)

    val uiState: StateFlow<InvitesUiState> = combine(
        combine(invites.profile, invites.preferences, invites.unreadCount, ::Triple),
        combine(invites.incoming, invites.outgoing, invites.peers, ::Triple),
        combine(selectedPeerId, uploadingPhoto, sendingInvite, ::Triple),
        combine(busyInviteId, errorMessage, ::Pair),
    ) { (profile, prefs, unread), (incoming, outgoing, peers), (peerId, uploading, sending), (busyId, error) ->
        InvitesUiState(
            profile = profile,
            preferences = prefs,
            incoming = incoming,
            outgoing = outgoing,
            peers = peers,
            unreadCount = unread,
            selectedPeerId = peerId,
            uploadingPhoto = uploading,
            sendingInvite = sending,
            busyInviteId = busyId,
            errorMessage = error,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), InvitesUiState())

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            invites.refresh()
            invites.loadPeers()
            if (invites.unreadCount.value > 0) {
                invites.markAllRead()
            }
        }
    }

    fun onBlendTitleChange(value: String) {
        blendTitle = value
    }

    fun onInviteMessageChange(value: String) {
        inviteMessage = value
    }

    fun selectPeer(peerId: Int?) {
        selectedPeerId.value = peerId
        errorMessage.value = null
    }

    fun clearError() {
        errorMessage.value = null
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
        val peerId = selectedPeerId.value ?: return
        if (sendingInvite.value) return
        sendingInvite.value = true
        errorMessage.value = null
        viewModelScope.launch {
            try {
                invites.sendInvite(peerId, blendTitle, inviteMessage)
                    .onSuccess {
                        blendTitle = ""
                        inviteMessage = ""
                        selectedPeerId.value = null
                    }
                    .onFailure { err ->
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
                invites.respond(inviteId, accept)
            } finally {
                busyInviteId.value = 0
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
    }
}
