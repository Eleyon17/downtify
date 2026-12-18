package com.henriquesebastiao.downtify.core.model

/** The signed-in user's profile and avatar metadata. */
data class UserProfile(
    val id: Int = 0,
    val username: String = "",
    val displayName: String = "",
    val email: String = "",
    val role: String = "",
    val hasAvatar: Boolean = false,
    val avatarVersion: String = "",
) {
    /** Display name when set, falling back to username. */
    val displayLabel: String
        get() = displayName.trim().ifEmpty { username.trim() }

    /** Single uppercase initial for accounts without a profile photo. */
    val initial: String
        get() = displayLabel.take(1).uppercase().ifEmpty { "?" }
}

/** Per-account preferences for Blend invitations and unread notification badges. */
data class InvitePreferences(
    val allowBlendInvites: String = ALLOW_EVERYONE,
    val inviteNotifications: Boolean = true,
    val blendAutoAddLibrary: Boolean = true,
    val blendShareListeningActivity: Boolean = true,
) {
    fun badgeCount(unreadCount: Int, pendingCount: Int): Int {
        if (!inviteNotifications) return 0
        val unread = unreadCount.coerceAtLeast(0)
        val pending = pendingCount.coerceAtLeast(0)
        return if (unread > 0) unread else pending
    }

    companion object {
        const val ALLOW_EVERYONE = "everyone"
        const val ALLOW_NOBODY = "nobody"
    }
}

/** Another user on the paired server, as shown in invite lists and peer pickers. */
data class InviteUserSummary(
    val id: Int = 0,
    val username: String = "",
    val displayName: String = "",
    val hasAvatar: Boolean = false,
    val avatarVersion: String = "",
    val acceptsInvites: Boolean = true,
) {
    val displayLabel: String
        get() = displayName.trim().ifEmpty { username.trim() }

    val initial: String
        get() = displayLabel.take(1).uppercase().ifEmpty { "?" }
}

/** A Duo or Group Blend invitation sent or received on the server. */
data class BlendInvite(
    val id: Int,
    val kind: String = "blend",
    val blendId: String = "",
    val title: String = "",
    val message: String = "",
    val status: String = STATUS_PENDING,
    val unread: Boolean = false,
    val createdAt: String = "",
    val sender: InviteUserSummary = InviteUserSummary(),
    val recipient: InviteUserSummary = InviteUserSummary(),
) {
    companion object {
        const val STATUS_PENDING = "pending"
        const val STATUS_ACCEPTED = "accepted"
        const val STATUS_DECLINED = "declined"
    }
}
