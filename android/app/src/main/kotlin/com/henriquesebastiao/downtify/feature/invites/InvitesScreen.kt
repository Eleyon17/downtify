package com.henriquesebastiao.downtify.feature.invites

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.henriquesebastiao.downtify.R
import com.henriquesebastiao.downtify.core.designsystem.component.ChoiceGroup
import com.henriquesebastiao.downtify.core.designsystem.component.DowntifyIcons
import com.henriquesebastiao.downtify.core.designsystem.component.PageHeader
import com.henriquesebastiao.downtify.core.designsystem.component.PhonePreviews
import com.henriquesebastiao.downtify.core.designsystem.component.SectionCard
import com.henriquesebastiao.downtify.core.designsystem.component.Tag
import com.henriquesebastiao.downtify.core.designsystem.component.TagTone
import com.henriquesebastiao.downtify.core.designsystem.theme.DowntifyTheme
import com.henriquesebastiao.downtify.core.designsystem.theme.Spacing
import com.henriquesebastiao.downtify.core.model.BlendInvite
import com.henriquesebastiao.downtify.core.model.BlendPlaylist
import com.henriquesebastiao.downtify.core.model.InvitePreferences
import com.henriquesebastiao.downtify.core.model.InviteUserSummary
import com.henriquesebastiao.downtify.core.model.UserProfile
import com.henriquesebastiao.downtify.ui.common.GroupTitle
import com.henriquesebastiao.downtify.ui.common.GroupedList
import com.henriquesebastiao.downtify.ui.common.GroupedRow
import com.henriquesebastiao.downtify.ui.common.LocalCoverUrls
import com.henriquesebastiao.downtify.ui.common.ProfileSwitcherHost
import com.henriquesebastiao.downtify.ui.common.RowAction
import com.henriquesebastiao.downtify.ui.common.UserAvatar
import com.henriquesebastiao.downtify.ui.common.UserAvatarStack
import com.henriquesebastiao.downtify.ui.common.songsCount
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun InvitesRoute(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenPlaylist: (String) -> Unit = {},
    viewModel: InvitesViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val loaded = readPickedImage(context, uri)
                if (loaded != null) {
                    viewModel.uploadPhoto(loaded.first, loaded.second)
                }
            }
        }
    }

    LaunchedEffect(state.unreadCount) {
        if (state.unreadCount > 0) viewModel.markAllRead()
    }

    InvitesScreen(
        state = state,
        recipientQuery = viewModel.recipientQuery,
        blendTitle = viewModel.blendTitle,
        inviteMessage = viewModel.inviteMessage,
        joinLinkText = viewModel.joinLinkText,
        actions = InvitesActions(
            onBack = onBack,
            onPickPhoto = {
                photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            onRemovePhoto = viewModel::removePhoto,
            onRecipientQueryChange = viewModel::onRecipientQueryChange,
            onSearchPeers = viewModel::searchPeers,
            onSelectPeer = viewModel::selectPeer,
            onBlendTitleChange = viewModel::onBlendTitleChange,
            onInviteMessageChange = viewModel::onInviteMessageChange,
            onSendInvite = viewModel::sendInvite,
            onShareInviteLink = { blendId ->
                viewModel.createShareableLink(blendId) { url ->
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, url)
                    }
                    runCatching { context.startActivity(Intent.createChooser(intent, url)) }
                }
            },
            onJoinLinkChange = viewModel::onJoinLinkChange,
            onJoinByLink = viewModel::joinByLink,
            onRespond = viewModel::respond,
            onDeleteInvite = viewModel::deleteInvite,
            onAllowInvites = viewModel::setAllowBlendInvites,
            onNotifications = viewModel::setInviteNotifications,
            onAutoAddLibrary = viewModel::setAutoAddLibrary,
            onShareListening = viewModel::setShareListening,
            onOpenPlaylist = onOpenPlaylist,
            onOpenBlendStory = viewModel::setStoryBlend,
            onDismissBlendStory = { viewModel.setStoryBlend(null) },
            onOpenInviteToBlend = viewModel::setInviteToBlend,
            onDismissInviteToBlend = { viewModel.setInviteToBlend(null) },
            onSendInviteToBlend = viewModel::sendInviteToBlend,
            onLeaveBlend = viewModel::leaveBlend,
        ),
        modifier = modifier,
    )
}

data class InvitesActions(
    val onBack: () -> Unit = {},
    val onPickPhoto: () -> Unit = {},
    val onRemovePhoto: () -> Unit = {},
    val onRecipientQueryChange: (String) -> Unit = {},
    val onSearchPeers: (String) -> Unit = {},
    val onSelectPeer: (InviteUserSummary?) -> Unit = {},
    val onBlendTitleChange: (String) -> Unit = {},
    val onInviteMessageChange: (String) -> Unit = {},
    val onSendInvite: () -> Unit = {},
    val onShareInviteLink: (String?) -> Unit = {},
    val onJoinLinkChange: (String) -> Unit = {},
    val onJoinByLink: () -> Unit = {},
    val onRespond: (inviteId: Int, accept: Boolean) -> Unit = { _, _ -> },
    val onDeleteInvite: (Int) -> Unit = {},
    val onAllowInvites: (String) -> Unit = {},
    val onNotifications: (Boolean) -> Unit = {},
    val onAutoAddLibrary: (Boolean) -> Unit = {},
    val onShareListening: (Boolean) -> Unit = {},
    val onOpenPlaylist: (String) -> Unit = {},
    val onOpenBlendStory: (BlendPlaylist) -> Unit = {},
    val onDismissBlendStory: () -> Unit = {},
    val onOpenInviteToBlend: (BlendPlaylist) -> Unit = {},
    val onDismissInviteToBlend: () -> Unit = {},
    val onSendInviteToBlend: (peerId: Int?, username: String, message: String) -> Unit = { _, _, _ -> },
    val onLeaveBlend: (String) -> Unit = {},
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun InvitesScreen(
    state: InvitesUiState,
    blendTitle: String,
    inviteMessage: String,
    actions: InvitesActions,
    modifier: Modifier = Modifier,
    recipientQuery: String = "",
    joinLinkText: String = "",
) {
    var showProfileSwitcher by rememberSaveable { mutableStateOf(false) }
    var confirmLeaveBlend by rememberSaveable { mutableStateOf<String?>(null) }
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val coverUrls = LocalCoverUrls.current
    val selectedPeer = state.selectedPeer
    val cleanQuery = recipientQuery.trim().trimStart('@').trim()
    val canSendInvite = !state.sendingInvite && (selectedPeer != null || cleanQuery.length >= 2)

    Scaffold(
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            PageHeader(
                title = stringResource(R.string.invites_title),
                onBack = actions.onBack,
                backLabel = stringResource(R.string.action_back),
                scrollBehavior = scrollBehavior,
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState()),
        ) {
            ProfilePhotoCard(
                profile = state.profile,
                uploading = state.uploadingPhoto,
                onPickPhoto = actions.onPickPhoto,
                onRemovePhoto = actions.onRemovePhoto,
                onSwitchProfile = { showProfileSwitcher = true },
            )

            GroupTitle(stringResource(R.string.blend_active_title))
            if (state.blends.isEmpty()) {
                SectionCard(modifier = Modifier.padding(horizontal = Spacing.screen)) {
                    Text(
                        text = stringResource(R.string.blend_empty_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(Spacing.xs))
                    Text(
                        text = stringResource(R.string.blend_empty_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                Column(
                    modifier = Modifier.padding(horizontal = Spacing.screen),
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                ) {
                    state.blends.forEach { blend ->
                        ActiveBlendCard(
                            blend = blend,
                            onOpenPlaylist = { actions.onOpenPlaylist(blend.playlistName) },
                            onOpenStory = { actions.onOpenBlendStory(blend) },
                            onInviteMore = { actions.onOpenInviteToBlend(blend) },
                            onShareLink = { actions.onShareInviteLink(blend.id) },
                            onLeave = { confirmLeaveBlend = blend.id },
                        )
                    }
                }
            }

            GroupTitle(stringResource(R.string.invites_incoming_title))
            if (state.incoming.isEmpty()) {
                SectionCard(modifier = Modifier.padding(horizontal = Spacing.screen)) {
                    Text(
                        text = stringResource(R.string.invites_empty_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(Spacing.xs))
                    Text(
                        text = stringResource(R.string.invites_empty_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                Column(
                    modifier = Modifier.padding(horizontal = Spacing.screen),
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                ) {
                    state.incoming.forEach { invite ->
                        IncomingInviteCard(
                            invite = invite,
                            avatarUrl = coverUrls.userAvatar(
                                invite.sender.id,
                                invite.sender.hasAvatar,
                                invite.sender.avatarVersion,
                            ),
                            busy = state.busyInviteId == invite.id,
                            onAccept = { actions.onRespond(invite.id, true) },
                            onDecline = { actions.onRespond(invite.id, false) },
                            onClear = { actions.onDeleteInvite(invite.id) },
                        )
                    }
                }
            }

            GroupTitle(stringResource(R.string.invites_send_title))
            SectionCard(modifier = Modifier.padding(horizontal = Spacing.screen)) {
                Text(
                    text = stringResource(R.string.invites_send_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(Spacing.md))
                OutlinedTextField(
                    value = recipientQuery,
                    onValueChange = actions.onRecipientQueryChange,
                    label = { Text(stringResource(R.string.invites_search_username_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(Spacing.xs))
                if (selectedPeer != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = Spacing.md, vertical = Spacing.xs),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                        ) {
                            UserAvatar(
                                avatarUrl = coverUrls.userAvatar(
                                    selectedPeer.id,
                                    selectedPeer.hasAvatar,
                                    selectedPeer.avatarVersion,
                                ),
                                initial = selectedPeer.initial,
                                contentDescription = selectedPeer.displayLabel,
                                size = 28.dp,
                            )
                            Text(
                                text = "${selectedPeer.displayLabel} (@${selectedPeer.username})",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(onClick = { actions.onSelectPeer(null) }) {
                                Icon(
                                    painter = painterResource(DowntifyIcons.Close),
                                    contentDescription = stringResource(R.string.invites_clear),
                                )
                            }
                        }
                    }
                } else if (cleanQuery.length >= 2) {
                    if (state.peers.isEmpty()) {
                        Text(
                            text = stringResource(R.string.invites_no_username_matches),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            state.peers.forEach { peer ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(enabled = peer.acceptsInvites) {
                                            actions.onSelectPeer(peer)
                                        },
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = Spacing.md, vertical = Spacing.sm),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                                    ) {
                                        UserAvatar(
                                            avatarUrl = coverUrls.userAvatar(
                                                peer.id,
                                                peer.hasAvatar,
                                                peer.avatarVersion,
                                            ),
                                            initial = peer.initial,
                                            contentDescription = peer.displayLabel,
                                            size = 30.dp,
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = peer.displayLabel,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = "@${peer.username}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        if (!peer.acceptsInvites) {
                                            Tag(
                                                label = stringResource(R.string.invites_blocked_tag),
                                                tone = TagTone.Surface,
                                                small = true,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Text(
                        text = stringResource(R.string.invites_search_username_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(Spacing.sm))
                OutlinedTextField(
                    value = blendTitle,
                    onValueChange = actions.onBlendTitleChange,
                    label = { Text(stringResource(R.string.invites_blend_name_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(Spacing.sm))
                OutlinedTextField(
                    value = inviteMessage,
                    onValueChange = actions.onInviteMessageChange,
                    label = { Text(stringResource(R.string.invites_note_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (!state.errorMessage.isNullOrBlank()) {
                    Spacer(Modifier.height(Spacing.xs))
                    Text(
                        text = state.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                Spacer(Modifier.height(Spacing.md))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm, Alignment.End),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                ) {
                    OutlinedButton(
                        onClick = { actions.onShareInviteLink(null) },
                        enabled = !state.sendingInvite,
                    ) {
                        Text(stringResource(R.string.blend_share_invite_link))
                    }
                    Button(
                        onClick = actions.onSendInvite,
                        enabled = canSendInvite,
                    ) {
                        Text(stringResource(R.string.invites_send_button))
                    }
                }
                Spacer(Modifier.height(Spacing.md))
                OutlinedTextField(
                    value = joinLinkText,
                    onValueChange = actions.onJoinLinkChange,
                    label = { Text(stringResource(R.string.blend_join_link_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(Spacing.xs))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    OutlinedButton(
                        onClick = actions.onJoinByLink,
                        enabled = joinLinkText.isNotBlank() && !state.sendingInvite,
                    ) {
                        Text(stringResource(R.string.blend_join_link_button))
                    }
                }
            }

            if (state.outgoing.isNotEmpty()) {
                Spacer(Modifier.height(Spacing.md))
                Column(
                    modifier = Modifier.padding(horizontal = Spacing.screen),
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                ) {
                    state.outgoing.forEach { invite ->
                        OutgoingInviteRow(
                            invite = invite,
                            avatarUrl = coverUrls.userAvatar(
                                invite.recipient.id,
                                invite.recipient.hasAvatar,
                                invite.recipient.avatarVersion,
                            ),
                            busy = state.busyInviteId == invite.id,
                            onCancelOrClear = { actions.onDeleteInvite(invite.id) },
                        )
                    }
                }
            }

            GroupTitle(stringResource(R.string.invites_prefs_title))
            val allowOptions = listOf(
                InvitePreferences.ALLOW_EVERYONE to stringResource(R.string.invites_allow_everyone),
                InvitePreferences.ALLOW_NOBODY to stringResource(R.string.invites_allow_nobody),
            )
            GroupedList(
                listOf(
                    GroupedRow(
                        title = stringResource(R.string.invites_allow_label),
                        summary = stringResource(R.string.invites_allow_hint),
                        icon = DowntifyIcons.Person,
                        action = RowAction.Control {
                            ChoiceGroup(
                                options = allowOptions.map { it.first },
                                selected = state.preferences.allowBlendInvites,
                                label = { value ->
                                    allowOptions.firstOrNull { it.first == value }?.second.orEmpty()
                                },
                                onSelect = actions.onAllowInvites,
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            )
                        },
                    ),
                    GroupedRow(
                        title = stringResource(R.string.invites_notifications_label),
                        summary = stringResource(R.string.invites_notifications_hint),
                        icon = DowntifyIcons.Notifications,
                        action = RowAction.Toggle(
                            checked = state.preferences.inviteNotifications,
                            onCheckedChange = actions.onNotifications,
                        ),
                    ),
                    GroupedRow(
                        title = stringResource(R.string.invites_auto_add_label),
                        summary = stringResource(R.string.invites_auto_add_hint),
                        icon = DowntifyIcons.Playlist,
                        action = RowAction.Toggle(
                            checked = state.preferences.blendAutoAddLibrary,
                            onCheckedChange = actions.onAutoAddLibrary,
                        ),
                    ),
                    GroupedRow(
                        title = stringResource(R.string.invites_share_listening_label),
                        summary = stringResource(R.string.invites_share_listening_hint),
                        icon = DowntifyIcons.Graphic,
                        action = RowAction.Toggle(
                            checked = state.preferences.blendShareListeningActivity,
                            onCheckedChange = actions.onShareListening,
                        ),
                    ),
                ),
            )
            Spacer(Modifier.height(Spacing.xxl))
        }
    }

    ProfileSwitcherHost(
        open = showProfileSwitcher,
        onDismiss = { showProfileSwitcher = false },
    )

    state.storyBlend?.let { storyBlend ->
        BlendStoryDialog(
            blend = storyBlend,
            onDismiss = actions.onDismissBlendStory,
            onOpenPlaylist = { actions.onOpenPlaylist(storyBlend.playlistName) },
        )
    }

    state.invitingToBlend?.let { targetBlend ->
        BlendAddListenerDialog(
            blend = targetBlend,
            peers = state.peers,
            sending = state.sendingInvite,
            errorMessage = state.errorMessage,
            onSearchPeers = actions.onSearchPeers,
            onSend = actions.onSendInviteToBlend,
            onDismiss = actions.onDismissInviteToBlend,
        )
    }

    confirmLeaveBlend?.let { leaveId ->
        val blendName = state.blends.firstOrNull { it.id == leaveId }?.name.orEmpty()
        AlertDialog(
            onDismissRequest = { confirmLeaveBlend = null },
            title = { Text(stringResource(R.string.blend_leave_confirm_title, blendName)) },
            text = { Text(stringResource(R.string.blend_leave_confirm_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmLeaveBlend = null
                        actions.onLeaveBlend(leaveId)
                    },
                ) {
                    Text(
                        stringResource(R.string.blend_leave),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmLeaveBlend = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ActiveBlendCard(
    blend: BlendPlaylist,
    onOpenPlaylist: () -> Unit,
    onOpenStory: () -> Unit,
    onInviteMore: () -> Unit,
    onLeave: () -> Unit,
    onShareLink: () -> Unit = {},
) {
    SectionCard(modifier = Modifier.clickable(onClick = onOpenPlaylist)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            UserAvatarStack(users = blend.members, size = 38.dp, maxShown = 4)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = blend.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = listOf(
                        blend.memberNamesLabel,
                        songsCount(blend.trackCount),
                        stringResource(R.string.blend_updates_daily),
                    ).filter { it.isNotBlank() }.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Tag(
                label = stringResource(R.string.blend_taste_match_pct, blend.effectiveTasteMatch()),
                tone = TagTone.Primary,
                small = true,
            )
        }
        Spacer(Modifier.height(Spacing.md))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            Button(onClick = onOpenPlaylist) {
                Text(stringResource(R.string.blend_open_playlist))
            }
            OutlinedButton(onClick = onOpenStory) {
                Text(stringResource(R.string.blend_taste_match_heading))
            }
            if (blend.canInviteMore) {
                TextButton(onClick = onInviteMore) {
                    Text(stringResource(R.string.blend_add_listener))
                }
                TextButton(onClick = onShareLink) {
                    Text(stringResource(R.string.blend_share_invite_link))
                }
            }
            TextButton(onClick = onLeave) {
                Text(
                    stringResource(R.string.blend_leave),
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProfilePhotoCard(
    profile: UserProfile?,
    uploading: Boolean,
    onPickPhoto: () -> Unit,
    onRemovePhoto: () -> Unit,
    onSwitchProfile: () -> Unit = {},
) {
    val coverUrls = LocalCoverUrls.current
    val avatarUrl = if (profile != null) {
        coverUrls.userAvatar(profile.id, profile.hasAvatar, profile.avatarVersion)
    } else {
        null
    }
    SectionCard(modifier = Modifier.padding(horizontal = Spacing.screen, vertical = Spacing.sm)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.lg),
        ) {
            UserAvatar(
                avatarUrl = avatarUrl,
                initial = profile?.initial.orEmpty(),
                contentDescription = stringResource(R.string.invites_profile_title),
                size = 64.dp,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = profile?.displayLabel?.takeIf { it.isNotBlank() }
                        ?: stringResource(R.string.invites_profile_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val username = profile?.username?.trim().orEmpty()
                if (username.isNotEmpty()) {
                    Text(
                        text = "@$username",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(Spacing.xs))
                Text(
                    text = stringResource(R.string.invites_profile_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(Spacing.md))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            Button(onClick = onPickPhoto, enabled = !uploading) {
                Text(
                    stringResource(
                        if (profile?.hasAvatar == true) {
                            R.string.invites_change_photo
                        } else {
                            R.string.invites_upload_photo
                        },
                    ),
                )
            }
            if (profile?.hasAvatar == true) {
                OutlinedButton(onClick = onRemovePhoto, enabled = !uploading) {
                    Text(stringResource(R.string.invites_remove_photo))
                }
            }
            OutlinedButton(onClick = onSwitchProfile) {
                Text(stringResource(R.string.profile_switch_action))
            }
        }
    }
}

@Composable
private fun IncomingInviteCard(
    invite: BlendInvite,
    avatarUrl: String?,
    busy: Boolean,
    onAccept: () -> Unit,
    onDecline: () -> Unit,
    onClear: () -> Unit,
) {
    SectionCard {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            UserAvatar(
                avatarUrl = avatarUrl,
                initial = invite.sender.initial,
                contentDescription = invite.sender.displayLabel,
                size = 44.dp,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = invite.title.ifBlank { invite.sender.displayLabel },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(
                        R.string.invites_from_user,
                        invite.sender.displayLabel,
                        invite.sender.username,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            InviteStatusTag(invite.status)
        }
        if (invite.message.isNotBlank()) {
            Spacer(Modifier.height(Spacing.sm))
            Text(
                text = "“${invite.message}”",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        Spacer(Modifier.height(Spacing.md))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm, Alignment.End),
        ) {
            if (invite.status == BlendInvite.STATUS_PENDING) {
                OutlinedButton(onClick = onDecline, enabled = !busy) {
                    Text(stringResource(R.string.invites_decline))
                }
                Button(onClick = onAccept, enabled = !busy) {
                    Text(stringResource(R.string.invites_accept))
                }
            } else {
                TextButton(onClick = onClear, enabled = !busy) {
                    Text(stringResource(R.string.invites_clear))
                }
            }
        }
    }
}

@Composable
private fun OutgoingInviteRow(
    invite: BlendInvite,
    avatarUrl: String?,
    busy: Boolean,
    onCancelOrClear: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.lg, vertical = Spacing.md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            UserAvatar(
                avatarUrl = avatarUrl,
                initial = invite.recipient.initial,
                contentDescription = invite.recipient.displayLabel,
                size = 36.dp,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = invite.title.ifBlank { invite.recipient.displayLabel },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(
                        R.string.invites_to_user,
                        invite.recipient.displayLabel,
                        invite.recipient.username,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            InviteStatusTag(invite.status)
            TextButton(onClick = onCancelOrClear, enabled = !busy) {
                Text(
                    stringResource(
                        if (invite.status == BlendInvite.STATUS_PENDING) {
                            R.string.action_cancel
                        } else {
                            R.string.invites_clear
                        },
                    ),
                )
            }
        }
    }
}

@Composable
private fun InviteStatusTag(status: String) {
    val (label, tone) = when (status) {
        BlendInvite.STATUS_ACCEPTED -> stringResource(R.string.invites_status_accepted) to TagTone.Primary
        BlendInvite.STATUS_DECLINED -> stringResource(R.string.invites_status_declined) to TagTone.Surface
        else -> stringResource(R.string.invites_status_pending) to TagTone.Secondary
    }
    Tag(label = label, tone = tone, small = true)
}

private suspend fun readPickedImage(context: Context, uri: Uri): Pair<ByteArray, String>? =
    withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val mime = resolver.getType(uri) ?: "image/jpeg"
        val bytes = resolver.openInputStream(uri)?.use { stream -> stream.readBytes() } ?: return@withContext null
        if (bytes.isEmpty() || bytes.size > MAX_PICKED_BYTES) return@withContext null
        bytes to mime
    }

private const val MAX_PICKED_BYTES = 5 * 1024 * 1024

@PhonePreviews
@Composable
private fun InvitesScreenPreview() {
    DowntifyTheme {
        InvitesScreen(
            state = InvitesUiState(
                profile = UserProfile(id = 1, username = "alex", displayName = "Alex Rivera"),
                incoming = listOf(
                    BlendInvite(
                        id = 1,
                        title = "Alex + Sam",
                        message = "Want to blend our libraries?",
                        unread = true,
                        sender = InviteUserSummary(id = 2, username = "sam", displayName = "Sam"),
                        recipient = InviteUserSummary(id = 1, username = "alex", displayName = "Alex Rivera"),
                    ),
                ),
            ),
            blendTitle = "",
            inviteMessage = "",
            actions = InvitesActions(),
        )
    }
}
