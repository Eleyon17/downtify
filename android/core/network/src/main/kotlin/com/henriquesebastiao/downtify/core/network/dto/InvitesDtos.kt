package com.henriquesebastiao.downtify.core.network.dto

import com.henriquesebastiao.downtify.core.model.BlendInvite
import com.henriquesebastiao.downtify.core.model.BlendMemberFlavor
import com.henriquesebastiao.downtify.core.model.BlendPairScore
import com.henriquesebastiao.downtify.core.model.BlendPlaylist
import com.henriquesebastiao.downtify.core.model.BlendTasteStory
import com.henriquesebastiao.downtify.core.model.BlendTrackAttribution
import com.henriquesebastiao.downtify.core.model.BlendUnitingTrack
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
    @SerialName("blend_id") val blendId: String? = null,
)

@Serializable
data class InviteWrapperDto(
    val invite: BlendInviteDto? = null,
    val blend: BlendDto? = null,
)

@Serializable
data class UnreadCountDto(
    @SerialName("unread_count") val unreadCount: Int = 0,
)

@Serializable
data class RespondInviteRequestDto(
    val action: String,
)

@Serializable
data class BlendTrackAttributionDto(
    val category: String = BlendTrackAttribution.CATEGORY_OVERLAP,
    @SerialName("user_ids") val userIds: List<Int> = emptyList(),
    val users: List<InviteUserDto> = emptyList(),
) {
    fun toModel(): BlendTrackAttribution = BlendTrackAttribution(
        category = category,
        userIds = userIds,
        users = users.map { it.toModel() },
    )
}

@Serializable
data class BlendUnitingTrackDto(
    @SerialName("track_id") val trackId: String = "",
    val file: String = "",
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val category: String = BlendTrackAttribution.CATEGORY_OVERLAP,
    val users: List<InviteUserDto> = emptyList(),
) {
    fun toModel(): BlendUnitingTrack = BlendUnitingTrack(
        trackId = trackId,
        file = file,
        title = title,
        artist = artist,
        album = album,
        category = category,
        users = users.map { it.toModel() },
    )
}

@Serializable
data class BlendPairScoreDto(
    @SerialName("user_a") val userA: InviteUserDto = InviteUserDto(),
    @SerialName("user_b") val userB: InviteUserDto = InviteUserDto(),
    @SerialName("taste_match") val tasteMatch: Int = 0,
) {
    fun toModel(): BlendPairScore = BlendPairScore(
        userA = userA.toModel(),
        userB = userB.toModel(),
        tasteMatch = tasteMatch,
    )
}

@Serializable
data class BlendMemberFlavorDto(
    val user: InviteUserDto = InviteUserDto(),
    @SerialName("top_genre") val topGenre: String = "",
    @SerialName("top_artist") val topArtist: String = "",
    @SerialName("tracks_contributed") val tracksContributed: Int = 0,
) {
    fun toModel(): BlendMemberFlavor = BlendMemberFlavor(
        user = user.toModel(),
        topGenre = topGenre,
        topArtist = topArtist,
        tracksContributed = tracksContributed,
    )
}

@Serializable
data class BlendStoryDto(
    @SerialName("taste_match") val tasteMatch: Int = 0,
    val vibe: String = "",
    @SerialName("uniting_track") val unitingTrack: BlendUnitingTrackDto? = null,
    @SerialName("shared_genres") val sharedGenres: List<String> = emptyList(),
    @SerialName("shared_artists") val sharedArtists: List<String> = emptyList(),
    @SerialName("pair_scores") val pairScores: List<BlendPairScoreDto> = emptyList(),
    @SerialName("member_flavors") val memberFlavors: List<BlendMemberFlavorDto> = emptyList(),
    @SerialName("category_counts") val categoryCounts: Map<String, Int> = emptyMap(),
) {
    fun toModel(): BlendTasteStory = BlendTasteStory(
        tasteMatch = tasteMatch,
        vibe = vibe,
        unitingTrack = unitingTrack?.toModel(),
        sharedGenres = sharedGenres,
        sharedArtists = sharedArtists,
        pairScores = pairScores.map { it.toModel() },
        memberFlavors = memberFlavors.map { it.toModel() },
        overlapCount = categoryCounts["overlap"] ?: 0,
        bridgeCount = categoryCounts["bridge"] ?: 0,
        discoveryCount = categoryCounts["discovery"] ?: 0,
    )
}

@Serializable
data class BlendDto(
    val id: String = "",
    val name: String = "",
    @SerialName("playlist_name") val playlistName: String = "",
    @SerialName("taste_match") val tasteMatch: Int = 0,
    @SerialName("member_count") val memberCount: Int = 0,
    @SerialName("max_members") val maxMembers: Int = BlendPlaylist.MAX_MEMBERS,
    @SerialName("can_invite_more") val canInviteMore: Boolean = true,
    val members: List<InviteUserDto> = emptyList(),
    @SerialName("track_count") val trackCount: Int = 0,
    @SerialName("track_ids") val trackIds: List<String> = emptyList(),
    @SerialName("track_attributions") val trackAttributions: Map<String, BlendTrackAttributionDto> = emptyMap(),
    @SerialName("uniting_track") val unitingTrack: BlendUnitingTrackDto? = null,
    val story: BlendStoryDto = BlendStoryDto(),
) {
    fun toModel(): BlendPlaylist = BlendPlaylist(
        id = id,
        name = name,
        playlistName = playlistName.ifBlank { name },
        tasteMatch = tasteMatch,
        memberCount = if (memberCount > 0) memberCount else members.size,
        maxMembers = maxMembers,
        canInviteMore = canInviteMore,
        members = members.map { it.toModel() },
        trackCount = if (trackCount > 0) trackCount else trackIds.size,
        trackIds = trackIds,
        trackAttributions = trackAttributions.mapValues { it.value.toModel() },
        unitingTrack = unitingTrack?.toModel(),
        story = story.toModel(),
    )
}

@Serializable
data class BlendsListDto(
    val blends: List<BlendDto> = emptyList(),
)

@Serializable
data class BlendWrapperDto(
    val blend: BlendDto? = null,
)

@Serializable
data class RenameBlendRequestDto(
    val name: String,
)

@Serializable
data class LeaveBlendResponseDto(
    val id: String = "",
    val left: Boolean = false,
    val deleted: Boolean = false,
)

@Serializable
data class CreateBlendInviteLinkRequestDto(
    @SerialName("blend_id") val blendId: String? = null,
    val title: String? = null,
)

@Serializable
data class BlendInviteLinkDto(
    val token: String = "",
    @SerialName("blend_id") val blendId: String = "",
    val title: String = "",
    @SerialName("join_path") val joinPath: String = "",
    @SerialName("expires_at") val expiresAt: String = "",
)

@Serializable
data class BlendInviteLinkWrapperDto(
    val link: BlendInviteLinkDto? = null,
)

@Serializable
data class JoinBlendLinkRequestDto(
    val token: String,
)
