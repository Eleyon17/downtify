package com.henriquesebastiao.downtify.core.network.dto

import com.henriquesebastiao.downtify.core.model.BlendInvite
import com.henriquesebastiao.downtify.core.model.InviteUserSummary
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class MeUserWrapperDto(
    val user: UserDto? = null,
)

@Serializable
data class InviteUserDto(
    val id: Int = 0,
    val username: String = "",
    @SerialName("display_name") val displayName: String = "",
    @SerialName("has_avatar") val hasAvatar: Boolean = false,
    @SerialName("avatar_version") val avatarVersion: String = "",
    @SerialName("avatar_url") val avatarUrl: String = "",
    @SerialName("accepts_invites") val acceptsInvites: Boolean = true,
) {
    fun toModel(): InviteUserSummary = InviteUserSummary(
        id = id,
        username = username,
        displayName = displayName,
        hasAvatar = hasAvatar,
        avatarVersion = avatarVersion,
        acceptsInvites = acceptsInvites,
    )
}

@Serializable
data class BlendInviteDto(
    val id: Int = 0,
    val kind: String = "blend",
    @SerialName("blend_id") val blendId: String = "",
    val title: String = "",
    val message: String = "",
    val status: String = BlendInvite.STATUS_PENDING,
    val unread: Boolean = false,
    @SerialName("created_at") val createdAt: String = "",
    val sender: InviteUserDto = InviteUserDto(),
    val recipient: InviteUserDto = InviteUserDto(),
) {
    fun toModel(): BlendInvite = BlendInvite(
        id = id,
        kind = kind,
        blendId = blendId,
        title = title,
        message = message,
        status = status,
        unread = unread,
        createdAt = createdAt,
        sender = sender.toModel(),
        recipient = recipient.toModel(),
    )
}

@Serializable
data class InvitesListDto(
    val incoming: List<BlendInviteDto> = emptyList(),
    val outgoing: List<BlendInviteDto> = emptyList(),
    @SerialName("unread_count") val unreadCount: Int = 0,
    @SerialName("pending_count") val pendingCount: Int = 0,
)

@Serializable
data class InvitePeersDto(
    val peers: List<InviteUserDto> = emptyList(),
)

@Serializable
data class SendInviteRequestDto(
    @SerialName("recipient_id") val recipientId: Int? = null,
    val username: String? = null,
    val kind: String = "blend",
    val title: String = "",
    val message: String = "",
)

@Serializable
data class InviteWrapperDto(
    val invite: BlendInviteDto? = null,
)

@Serializable
data class UnreadCountDto(
    @SerialName("unread_count") val unreadCount: Int = 0,
)

@Serializable
data class RespondInviteRequestDto(
    val action: String,
)
