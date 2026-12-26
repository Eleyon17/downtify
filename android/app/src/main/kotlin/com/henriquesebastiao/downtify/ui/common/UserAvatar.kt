package com.henriquesebastiao.downtify.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import com.henriquesebastiao.downtify.core.designsystem.component.DowntifyLogo
import com.henriquesebastiao.downtify.core.designsystem.component.PhonePreviews
import com.henriquesebastiao.downtify.core.designsystem.theme.DowntifyTheme
import com.henriquesebastiao.downtify.core.designsystem.theme.DowntifyType
import com.henriquesebastiao.downtify.core.designsystem.theme.Spacing
import com.henriquesebastiao.downtify.core.model.InviteUserSummary

/**
 * Circular profile photo loaded through the app's authenticated Coil loader, falling back to the
 * account's initial (or [DowntifyLogo] when no account is loaded yet), with an optional unread
 * notification badge pill on the top-end corner.
 */
@Composable
fun UserAvatar(
    avatarUrl: String?,
    initial: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    size: Dp = 32.dp,
    badgeCount: Int = 0,
) {
    val cleanUrl = avatarUrl?.takeIf { it.isNotBlank() }
    var loaded by remember(cleanUrl) { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme

    Box(modifier = modifier.size(size)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(scheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            if (!loaded) {
                if (initial.isNotBlank()) {
                    Text(
                        text = initial.take(1).uppercase(),
                        style = if (size >= 48.dp) {
                            MaterialTheme.typography.titleLarge
                        } else {
                            MaterialTheme.typography.labelLarge
                        },
                        fontWeight = FontWeight.Bold,
                        color = scheme.onPrimaryContainer,
                    )
                } else {
                    DowntifyLogo(size = size)
                }
            }
            if (cleanUrl != null) {
                AsyncImage(
                    model = cleanUrl,
                    contentDescription = contentDescription,
                    contentScale = ContentScale.Crop,
                    onState = { state -> loaded = state is AsyncImagePainter.State.Success },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        if (badgeCount > 0) {
            val badgeText = if (badgeCount > MAX_SINGLE_DIGIT_BADGE) "9+" else badgeCount.toString()
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 4.dp, y = (-3).dp)
                    .defaultMinSize(minWidth = 18.dp, minHeight = 18.dp)
                    .clip(CircleShape)
                    .background(scheme.primary)
                    .border(2.dp, scheme.surface, CircleShape)
                    .padding(horizontal = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = badgeText,
                    style = DowntifyType.dataSmall,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onPrimary,
                )
            }
        }
    }
}

private const val MAX_SINGLE_DIGIT_BADGE = 9

/**
 * Overlapping circular profile avatars for Duo & Group Blend participants and per-track attribution.
 */
@Composable
fun UserAvatarStack(
    users: List<InviteUserSummary>,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    maxShown: Int = 4,
) {
    if (users.isEmpty()) return
    val coverUrls = LocalCoverUrls.current
    val scheme = MaterialTheme.colorScheme
    val visible = users.take(maxShown)
    val extra = (users.size - visible.size).coerceAtLeast(0)
    val overlap = (size * 0.28f).coerceAtLeast(4.dp)

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(-overlap),
    ) {
        visible.forEach { user ->
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .border(1.5.dp, scheme.surface, CircleShape),
            ) {
                UserAvatar(
                    avatarUrl = coverUrls.userAvatar(user.id, user.hasAvatar, user.avatarVersion),
                    initial = user.initial,
                    contentDescription = user.displayLabel,
                    size = size,
                )
            }
        }
        if (extra > 0) {
            Box(
                modifier = Modifier
                    .size(size)
                    .clip(CircleShape)
                    .background(scheme.secondaryContainer)
                    .border(1.5.dp, scheme.surface, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "+$extra",
                    style = DowntifyType.dataSmall,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSecondaryContainer,
                )
            }
        }
    }
}

@PhonePreviews
@Composable
private fun UserAvatarPreview() {
    DowntifyTheme {
        Surface {
            Box(Modifier.padding(Spacing.lg)) {
                UserAvatar(
                    avatarUrl = null,
                    initial = "S",
                    contentDescription = null,
                    size = 40.dp,
                    badgeCount = 3,
                )
            }
        }
    }
}
