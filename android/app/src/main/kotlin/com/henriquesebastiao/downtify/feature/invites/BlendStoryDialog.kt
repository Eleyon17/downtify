package com.henriquesebastiao.downtify.feature.invites

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.henriquesebastiao.downtify.R
import com.henriquesebastiao.downtify.core.designsystem.component.DowntifyIcons
import com.henriquesebastiao.downtify.core.designsystem.component.PhonePreviews
import com.henriquesebastiao.downtify.core.designsystem.component.Tag
import com.henriquesebastiao.downtify.core.designsystem.component.TagTone
import com.henriquesebastiao.downtify.core.designsystem.theme.DowntifyTheme
import com.henriquesebastiao.downtify.core.designsystem.theme.Spacing
import com.henriquesebastiao.downtify.core.model.BlendMemberFlavor
import com.henriquesebastiao.downtify.core.model.BlendPlaylist
import com.henriquesebastiao.downtify.core.model.BlendTasteStory
import com.henriquesebastiao.downtify.core.model.BlendUnitingTrack
import com.henriquesebastiao.downtify.core.model.InviteUserSummary
import com.henriquesebastiao.downtify.ui.common.LocalCoverUrls
import com.henriquesebastiao.downtify.ui.common.UserAvatar
import kotlinx.coroutines.delay
import com.henriquesebastiao.downtify.ui.common.UserAvatarStack
import com.henriquesebastiao.downtify.ui.common.songsCount

/**
 * Spotify Wrapped-style shareable Taste Match story dialog showing compatibility percentage,
 * overlapping member avatars, the song that unites the group, shared genres/artists, and pairwise
 * compatibility for 3-10 person Group Blends.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BlendStoryDialog(
    blend: BlendPlaylist,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenPlaylist: (() -> Unit)? = null,
    onPlayUnitingTrack: ((BlendUnitingTrack) -> Unit)? = null,
) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val score = blend.effectiveTasteMatch()
    val story = blend.story
    val uniting = blend.effectiveUnitingTrack()
    val vibeText = when {
        story.vibe == "cosmic_wavelength" || score >= 85 -> stringResource(R.string.blend_vibe_cosmic)
        story.vibe == "kindred_rotation" || score >= 68 -> stringResource(R.string.blend_vibe_kindred)
        story.vibe == "sweet_spot_contrast" || score >= 48 -> stringResource(R.string.blend_vibe_contrast)
        else -> stringResource(R.string.blend_vibe_opposites)
    }
    val tasteFormatted = stringResource(R.string.blend_taste_match_pct, score)
    val unitingLabel = stringResource(R.string.blend_uniting_song_label)
    val genresLabel = stringResource(R.string.blend_shared_genres_label)

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = modifier,
        title = { Text(stringResource(R.string.blend_story_title)) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    scheme.primaryContainer,
                                    scheme.secondaryContainer,
                                ),
                            ),
                        )
                        .padding(Spacing.lg),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                    ) {
                        UserAvatarStack(
                            users = blend.members,
                            size = 44.dp,
                            maxShown = 6,
                        )
                        Text(
                            text = stringResource(R.string.blend_taste_match_heading).uppercase(),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = scheme.onPrimaryContainer,
                        )
                        Text(
                            text = "$score%",
                            style = MaterialTheme.typography.displayMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = scheme.onPrimaryContainer,
                        )
                        Text(
                            text = vibeText,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = scheme.onPrimaryContainer,
                            textAlign = TextAlign.Center,
                        )
                        if (blend.memberNamesLabel.isNotBlank()) {
                            Text(
                                text = blend.memberNamesLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onPrimaryContainer.copy(alpha = 0.8f),
                                textAlign = TextAlign.Center,
                            )
                        }

                        if (uniting != null && uniting.title.isNotBlank()) {
                            Spacer(Modifier.height(Spacing.xs))
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = scheme.surface.copy(alpha = 0.92f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(
                                        if (onPlayUnitingTrack != null) {
                                            Modifier.clickable { onPlayUnitingTrack(uniting) }
                                        } else {
                                            Modifier
                                        },
                                    ),
                            ) {
                                Row(
                                    modifier = Modifier.padding(Spacing.md),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = unitingLabel.uppercase(),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = scheme.primary,
                                        )
                                        Text(
                                            text = uniting.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (uniting.artist.isNotBlank()) {
                                            Text(
                                                text = uniting.artist,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = scheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                    UserAvatarStack(users = uniting.users, size = 22.dp, maxShown = 3)
                                    if (onPlayUnitingTrack != null) {
                                        IconButton(onClick = { onPlayUnitingTrack(uniting) }) {
                                            Icon(
                                                painter = painterResource(DowntifyIcons.Play),
                                                contentDescription = uniting.title,
                                                tint = scheme.primary,
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (story.sharedGenres.isNotEmpty() || story.sharedArtists.isNotEmpty()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(Spacing.xs, Alignment.CenterHorizontally),
                                verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                            ) {
                                story.sharedGenres.forEach { genre ->
                                    Tag(label = genre, tone = TagTone.Primary, small = true)
                                }
                                story.sharedArtists.forEach { artist ->
                                    Tag(label = artist, tone = TagTone.Surface, small = true)
                                }
                            }
                        }
                    }
                }

                if (story.pairScores.size > 1) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = scheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(Spacing.md),
                            verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                        ) {
                            Text(
                                text = stringResource(R.string.blend_pair_breakdown_title),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                            )
                            story.pairScores.take(5).forEach { pair ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        UserAvatarStack(
                                            users = listOf(pair.userA, pair.userB),
                                            size = 22.dp,
                                        )
                                        Text(
                                            text = "${pair.userA.displayLabel} & ${pair.userB.displayLabel}",
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Text(
                                        text = "${pair.tasteMatch}%",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = scheme.primary,
                                    )
                                }
                            }
                        }
                    }
                }

                if (story.memberFlavors.isNotEmpty()) {
                    val coverUrls = LocalCoverUrls.current
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = scheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(Spacing.md),
                            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                        ) {
                            Text(
                                text = stringResource(R.string.blend_listeners_title),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                            )
                            story.memberFlavors.forEach { flavor ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                                ) {
                                    UserAvatar(
                                        avatarUrl = coverUrls.userAvatar(
                                            flavor.user.id,
                                            flavor.user.hasAvatar,
                                            flavor.user.avatarVersion,
                                        ),
                                        initial = flavor.user.initial,
                                        contentDescription = flavor.user.displayLabel,
                                        size = 28.dp,
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = flavor.user.displayLabel,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        val sub = listOf(flavor.topGenre, flavor.topArtist)
                                            .filter { it.isNotBlank() }
                                            .joinToString(" · ")
                                        if (sub.isNotBlank()) {
                                            Text(
                                                text = sub,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = scheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                    Text(
                                        text = songsCount(flavor.tracksContributed),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = scheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                FilledTonalButton(
                    onClick = {
                        val shareText = blend.formatShareCard(
                            tasteMatchFormatted = tasteFormatted,
                            unitingLabel = unitingLabel,
                            genresLabel = genresLabel,
                        )
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, blend.name)
                            putExtra(Intent.EXTRA_TEXT, shareText)
                        }
                        runCatching {
                            context.startActivity(Intent.createChooser(intent, blend.name))
                        }
                    },
                ) {
                    Text(stringResource(R.string.blend_share_story))
                }
                if (onOpenPlaylist != null) {
                    Button(
                        onClick = {
                            onDismiss()
                            onOpenPlaylist()
                        },
                    ) {
                        Text(stringResource(R.string.blend_open_playlist))
                    }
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

/**
 * Dialog for inviting an additional listener (up to 10 total participants) to an active Blend
 * by searching `@username` without exposing the full server user list.
 */
@Composable
fun BlendAddListenerDialog(
    blend: BlendPlaylist,
    peers: List<InviteUserSummary>,
    sending: Boolean,
    onSearchPeers: (String) -> Unit,
    onSend: (peerId: Int?, username: String, message: String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    errorMessage: String? = null,
) {
    val coverUrls = LocalCoverUrls.current
    val existingIds = blend.members.map { it.id }.toSet()
    val candidates = peers.filter { it.id !in existingIds }
    var query by rememberSaveable { mutableStateOf("") }
    var selectedPeerId by rememberSaveable { mutableStateOf<Int?>(null) }
    var selectedLabel by rememberSaveable { mutableStateOf("") }
    var selectedUsername by rememberSaveable { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf("") }
    val cleanQuery = query.trim().trimStart('@').trim()

    LaunchedEffect(cleanQuery) {
        if (cleanQuery.length >= 2 && cleanQuery.count { it.isLetterOrDigit() } >= 2) {
            delay(220)
            onSearchPeers(cleanQuery)
        } else {
            onSearchPeers("")
        }
    }

    val canSend = !sending && (selectedPeerId != null || cleanQuery.length >= 2)

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = modifier,
        title = { Text(stringResource(R.string.blend_add_listener)) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                Text(
                    text = stringResource(
                        R.string.blend_participants_count,
                        blend.members.size,
                        BlendPlaylist.MAX_MEMBERS,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = query,
                    onValueChange = { next ->
                        query = next
                        val nextClean = next.trim().trimStart('@').trim()
                        if (selectedPeerId != null && !nextClean.equals(selectedUsername, ignoreCase = true)) {
                            selectedPeerId = null
                            selectedLabel = ""
                            selectedUsername = ""
                        }
                    },
                    label = { Text(stringResource(R.string.invites_search_username_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (selectedPeerId != null) {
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
                            Text(
                                text = "$selectedLabel (@$selectedUsername)",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(
                                onClick = {
                                    selectedPeerId = null
                                    selectedLabel = ""
                                    selectedUsername = ""
                                    query = ""
                                },
                            ) {
                                Icon(
                                    painter = painterResource(DowntifyIcons.Close),
                                    contentDescription = stringResource(R.string.invites_clear),
                                )
                            }
                        }
                    }
                } else if (cleanQuery.length >= 2) {
                    if (candidates.isEmpty()) {
                        Text(
                            text = stringResource(R.string.invites_no_username_matches),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        candidates.forEach { peer ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = peer.acceptsInvites) {
                                        selectedPeerId = peer.id
                                        selectedLabel = peer.displayLabel
                                        selectedUsername = peer.username
                                        query = "@${peer.username}"
                                    }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                            ) {
                                UserAvatar(
                                    avatarUrl = coverUrls.userAvatar(peer.id, peer.hasAvatar, peer.avatarVersion),
                                    initial = peer.initial,
                                    contentDescription = peer.displayLabel,
                                    size = 32.dp,
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(peer.displayLabel, style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        "@${peer.username}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                } else {
                    Text(
                        text = stringResource(R.string.invites_search_username_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text(stringResource(R.string.invites_note_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (!errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = canSend,
                onClick = { onSend(selectedPeerId, cleanQuery, note) },
            ) {
                Text(stringResource(R.string.invites_send_button))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

@PhonePreviews
@Composable
private fun BlendStoryDialogPreview() {
    val alex = InviteUserSummary(id = 1, username = "alex", displayName = "Alex")
    val sam = InviteUserSummary(id = 2, username = "sam", displayName = "Sam")
    DowntifyTheme {
        BlendStoryDialog(
            blend = BlendPlaylist(
                id = "blend_1",
                name = "Alex + Sam",
                tasteMatch = 89,
                members = listOf(alex, sam),
                trackCount = 30,
                story = BlendTasteStory(
                    tasteMatch = 89,
                    vibe = "cosmic_wavelength",
                    unitingTrack = BlendUnitingTrack(
                        title = "One More Time",
                        artist = "Daft Punk",
                        users = listOf(alex, sam),
                    ),
                    sharedGenres = listOf("Electronic", "Indie"),
                    memberFlavors = listOf(
                        BlendMemberFlavor(user = alex, topGenre = "Electronic", tracksContributed = 18),
                        BlendMemberFlavor(user = sam, topGenre = "Indie", tracksContributed = 16),
                    ),
                ),
            ),
            onDismiss = {},
            onOpenPlaylist = {},
        )
    }
}
