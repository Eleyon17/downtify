package com.henriquesebastiao.downtify.ui.common

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.henriquesebastiao.downtify.R
import com.henriquesebastiao.downtify.core.data.session.AddAccountResult
import com.henriquesebastiao.downtify.core.data.session.ServerRepository
import com.henriquesebastiao.downtify.core.designsystem.component.DowntifyIcons
import com.henriquesebastiao.downtify.core.designsystem.component.Tag
import com.henriquesebastiao.downtify.core.designsystem.component.TagTone
import com.henriquesebastiao.downtify.core.designsystem.theme.Spacing
import com.henriquesebastiao.downtify.core.network.session.Session
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ProfileSwitcherUiState(
    val activeSession: Session? = null,
    val savedSessions: List<Session> = emptyList(),
    val busy: Boolean = false,
    val errorCode: AddAccountResult? = null,
)

@HiltViewModel
class ProfileSwitcherViewModel @Inject constructor(
    private val server: ServerRepository,
) : ViewModel() {
    private val busy = MutableStateFlow(false)
    private val errorCode = MutableStateFlow<AddAccountResult?>(null)

    val uiState: StateFlow<ProfileSwitcherUiState> = combine(
        server.session,
        server.savedSessions,
        busy,
        errorCode,
    ) { active, saved, isBusy, err ->
        ProfileSwitcherUiState(
            activeSession = active,
            savedSessions = saved,
            busy = isBusy,
            errorCode = err,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), ProfileSwitcherUiState())

    fun clearError() {
        errorCode.value = null
    }

    fun switchTo(profileKey: String, onSwitched: () -> Unit) {
        if (busy.value) return
        busy.value = true
        errorCode.value = null
        viewModelScope.launch {
            try {
                if (server.switchProfile(profileKey)) {
                    onSwitched()
                }
            } finally {
                busy.value = false
            }
        }
    }

    fun removeProfile(profileKey: String) {
        if (busy.value) return
        busy.value = true
        errorCode.value = null
        viewModelScope.launch {
            try {
                server.removeProfile(profileKey)
            } finally {
                busy.value = false
            }
        }
    }

    fun addAccount(address: String, username: String, password: String, onAdded: () -> Unit) {
        if (busy.value || username.isBlank() || password.isEmpty()) return
        busy.value = true
        errorCode.value = null
        viewModelScope.launch {
            try {
                when (val result = server.addAccount(address, username, password)) {
                    is AddAccountResult.Added -> onAdded()
                    else -> errorCode.value = result
                }
            } finally {
                busy.value = false
            }
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}

@Composable
fun ProfileSwitcherHost(
    open: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenInvites: (() -> Unit)? = null,
    viewModel: ProfileSwitcherViewModel = hiltViewModel(),
) {
    if (!open) return
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(open) {
        if (open) viewModel.clearError()
    }
    ProfileSwitcherDialog(
        state = state,
        onSwitch = { key -> viewModel.switchTo(key, onDismiss) },
        onRemove = viewModel::removeProfile,
        onAddAccount = { addr, user, pass -> viewModel.addAccount(addr, user, pass, onDismiss) },
        onDismiss = onDismiss,
        modifier = modifier,
        onOpenInvites = onOpenInvites?.let { openInv ->
            {
                onDismiss()
                openInv()
            }
        },
    )
}

@Composable
fun ProfileSwitcherDialog(
    state: ProfileSwitcherUiState,
    onSwitch: (String) -> Unit,
    onRemove: (String) -> Unit,
    onAddAccount: (address: String, username: String, password: String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenInvites: (() -> Unit)? = null,
) {
    var addingAccount by rememberSaveable { mutableStateOf(false) }
    var serverAddress by rememberSaveable(state.activeSession?.baseUrl) {
        mutableStateOf(state.activeSession?.baseUrl.orEmpty())
    }
    var username by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    val distinctServers = state.savedSessions.map { it.serverId.ifBlank { it.baseUrl } }.distinct().size > 1
    val activeKey = state.activeSession?.profileKey

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = modifier,
        title = { Text(stringResource(R.string.profile_switch_title)) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                Text(
                    text = stringResource(R.string.profile_switch_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                state.savedSessions.forEach { acct ->
                    val isActive = acct.profileKey == activeKey
                    val avatarUrl = if (acct.userId > 0) {
                        CoverUrls(acct.baseUrl).userAvatar(acct.userId, acct.hasAvatar, acct.avatarVersion)
                    } else {
                        null
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (isActive) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !state.busy) {
                                if (!isActive) {
                                    onSwitch(acct.profileKey)
                                } else {
                                    onOpenInvites?.invoke()
                                }
                            },
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = Spacing.md, top = Spacing.sm, bottom = Spacing.sm, end = Spacing.xs),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                        ) {
                            UserAvatar(
                                avatarUrl = avatarUrl,
                                initial = acct.initial,
                                contentDescription = acct.displayLabel,
                                size = 38.dp,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                                ) {
                                    Text(
                                        text = acct.displayLabel,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (isActive) {
                                        Tag(
                                            label = stringResource(R.string.profile_active_badge),
                                            tone = TagTone.Primary,
                                            small = true,
                                        )
                                    }
                                }
                                val subtitle = buildString {
                                    if (acct.username.isNotBlank()) append("@${acct.username}")
                                    if (distinctServers) {
                                        if (isNotEmpty()) append(" · ")
                                        append(acct.serverName.ifBlank { acct.baseUrl })
                                    }
                                }
                                if (subtitle.isNotBlank()) {
                                    Text(
                                        text = subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            IconButton(
                                onClick = { onRemove(acct.profileKey) },
                                enabled = !state.busy,
                            ) {
                                Icon(
                                    painter = painterResource(DowntifyIcons.Close),
                                    contentDescription = stringResource(
                                        R.string.profile_remove_account,
                                        acct.displayLabel,
                                    ),
                                )
                            }
                        }
                    }
                }

                if (!addingAccount) {
                    OutlinedButton(
                        onClick = {
                            addingAccount = true
                            username = ""
                            password = ""
                        },
                        enabled = !state.busy,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.profile_add_account))
                    }
                } else {
                    Spacer(Modifier.height(Spacing.xs))
                    OutlinedTextField(
                        value = serverAddress,
                        onValueChange = { serverAddress = it },
                        label = { Text(stringResource(R.string.profile_server_address_label)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it },
                        label = { Text(stringResource(R.string.profile_username_label)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text(stringResource(R.string.profile_password_label)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm, Alignment.End),
                    ) {
                        TextButton(
                            onClick = { addingAccount = false },
                            enabled = !state.busy,
                        ) {
                            Text(stringResource(R.string.action_cancel))
                        }
                        Button(
                            onClick = { onAddAccount(serverAddress, username, password) },
                            enabled = !state.busy && username.isNotBlank() && password.isNotEmpty(),
                        ) {
                            Text(stringResource(R.string.profile_sign_in_button))
                        }
                    }
                }

                val errText = when (val err = state.errorCode) {
                    null, is AddAccountResult.Added -> null
                    AddAccountResult.WrongPassword -> stringResource(R.string.sign_in_error_wrong)
                    AddAccountResult.SignInOff -> stringResource(R.string.sign_in_error_off)
                    AddAccountResult.InvalidAddress -> stringResource(R.string.connect_error_invalid)
                    AddAccountResult.Unreachable -> stringResource(R.string.connect_error_unreachable)
                    AddAccountResult.NotCompatibleServer -> stringResource(R.string.connect_error_not_downtify)
                    is AddAccountResult.Failed -> err.detail
                }
                if (!errText.isNullOrBlank()) {
                    Text(
                        text = errText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            if (onOpenInvites != null) {
                TextButton(onClick = onOpenInvites) {
                    Text(stringResource(R.string.invites_open_settings))
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}
