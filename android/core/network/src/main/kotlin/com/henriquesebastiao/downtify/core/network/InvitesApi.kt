package com.henriquesebastiao.downtify.core.network

import com.henriquesebastiao.downtify.core.network.dto.BlendInviteLinkWrapperDto
import com.henriquesebastiao.downtify.core.network.dto.BlendWrapperDto
import com.henriquesebastiao.downtify.core.network.dto.BlendsListDto
import com.henriquesebastiao.downtify.core.network.dto.CreateBlendInviteLinkRequestDto
import com.henriquesebastiao.downtify.core.network.dto.InvitePeersDto
import com.henriquesebastiao.downtify.core.network.dto.InviteWrapperDto
import com.henriquesebastiao.downtify.core.network.dto.InvitesListDto
import com.henriquesebastiao.downtify.core.network.dto.JoinBlendLinkRequestDto
import com.henriquesebastiao.downtify.core.network.dto.LeaveBlendResponseDto
import com.henriquesebastiao.downtify.core.network.dto.MeUserWrapperDto
import com.henriquesebastiao.downtify.core.network.dto.RenameBlendRequestDto
import com.henriquesebastiao.downtify.core.network.dto.RespondInviteRequestDto
import com.henriquesebastiao.downtify.core.network.dto.SendInviteRequestDto
import com.henriquesebastiao.downtify.core.network.dto.UnreadCountDto
import kotlinx.serialization.json.JsonObject
import okhttp3.RequestBody
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Profile photo and Blend/user invite endpoints (`/api/v1/me/avatar`, `/api/v1/me/invites…`),
 * kept in their own Retrofit interface like [TrashApi] so [DowntifyApi] stays compact.
 */
interface InvitesApi {
    @POST("api/v1/me/avatar")
    suspend fun uploadMyAvatar(@Body body: RequestBody): MeUserWrapperDto

    @DELETE("api/v1/me/avatar")
    suspend fun deleteMyAvatar(): MeUserWrapperDto

    @GET("api/v1/me/invites")
    suspend fun listMyInvites(): InvitesListDto

    @GET("api/v1/me/invites/peers")
    suspend fun listPeers(@Query("q") query: String = ""): InvitePeersDto

    @POST("api/v1/me/invites")
    suspend fun sendInvite(@Body body: SendInviteRequestDto): InviteWrapperDto

    @POST("api/v1/me/invites/read")
    suspend fun markRead(): UnreadCountDto

    @POST("api/v1/me/invites/{id}/respond")
    suspend fun respondInvite(
        @Path("id") inviteId: Int,
        @Body body: RespondInviteRequestDto,
    ): InviteWrapperDto

    @DELETE("api/v1/me/invites/{id}")
    suspend fun deleteInvite(@Path("id") inviteId: Int): JsonObject

    @GET("api/v1/blends")
    suspend fun listBlends(): BlendsListDto

    @GET("api/v1/blends/{id}")
    suspend fun getBlend(@Path("id") blendId: String): BlendWrapperDto

    @POST("api/v1/blends/{id}/refresh")
    suspend fun refreshBlend(@Path("id") blendId: String): BlendWrapperDto

    @PATCH("api/v1/blends/{id}")
    suspend fun renameBlend(
        @Path("id") blendId: String,
        @Body body: RenameBlendRequestDto,
    ): BlendWrapperDto

    @POST("api/v1/blends/{id}/leave")
    suspend fun leaveBlend(@Path("id") blendId: String): LeaveBlendResponseDto

    @POST("api/v1/blends/invite-links")
    suspend fun createBlendInviteLink(
        @Body body: CreateBlendInviteLinkRequestDto,
    ): BlendInviteLinkWrapperDto

    @POST("api/v1/blends/invite-links/join")
    suspend fun joinBlendInviteLink(@Body body: JoinBlendLinkRequestDto): BlendWrapperDto
}
