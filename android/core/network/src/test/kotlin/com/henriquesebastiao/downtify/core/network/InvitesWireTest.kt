package com.henriquesebastiao.downtify.core.network

import com.henriquesebastiao.downtify.core.network.dto.UserPreferencesDto
import com.henriquesebastiao.downtify.core.network.live.LiveEvent
import com.henriquesebastiao.downtify.core.network.live.LiveUpdatesClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class InvitesWireTest {
    @Test
    fun parsesInviteWebSocketFrames() {
        assertEquals(
            LiveEvent.InvitesChanged,
            LiveUpdatesClient.parse("""{"type":"invite_received","invite":{"id":1}}"""),
        )
        assertEquals(
            LiveEvent.InvitesChanged,
            LiveUpdatesClient.parse("""{"type":"invite_updated","unread_count":0}"""),
        )
    }

    @Test
    fun buildsAuthenticatedAvatarUrls() {
        assertEquals(
            "http://nas.local:8000/api/v1/users/7/avatar?v=12345",
            ServerUrls.userAvatar("http://nas.local:8000/", 7, "12345"),
        )
        assertEquals(
            "http://nas.local:8000/api/v1/users/7/avatar",
            ServerUrls.userAvatar("http://nas.local:8000", 7, ""),
        )
    }

    @Test
    fun omitsUnsetPreferenceFieldsOnPartialUpdate() {
        val encoded = NetworkJson.encodeToString(
            UserPreferencesDto.serializer(),
            UserPreferencesDto(allowBlendInvites = "nobody"),
        )
        assertEquals("""{"allow_blend_invites":"nobody"}""", encoded)
        assertFalse(encoded.contains("hide_public_playlists_by_default"))
    }
}
