package com.henriquesebastiao.downtify.core.network

import com.henriquesebastiao.downtify.core.model.BlendTrackAttribution
import com.henriquesebastiao.downtify.core.network.dto.BlendWrapperDto
import com.henriquesebastiao.downtify.core.network.dto.PlaylistDto
import com.henriquesebastiao.downtify.core.network.dto.UserPreferencesDto
import com.henriquesebastiao.downtify.core.network.live.LiveEvent
import com.henriquesebastiao.downtify.core.network.live.LiveUpdatesClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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
        assertEquals(
            LiveEvent.InvitesChanged,
            LiveUpdatesClient.parse("""{"type":"blend_updated","blend_id":"blend_123"}"""),
        )
    }

    @Test
    fun decodesBlendPlaylistAndTrackAttributions() {
        val rawPlaylist = """
            {
                "name": "Alex + Sam",
                "blend": true,
                "blend_id": "blend_abc",
                "taste_match": 88,
                "track_ids": ["t1", "t2"],
                "members": [{"id": 1, "username": "alex", "display_name": "Alex"}]
            }
        """.trimIndent()
        val playlist = NetworkJson.decodeFromString(PlaylistDto.serializer(), rawPlaylist).toModel()
        assertTrue(playlist.blend)
        assertEquals("blend_abc", playlist.blendId)
        assertEquals(88, playlist.tasteMatch)
        assertEquals(1, playlist.members.size)

        val rawBlend = """
            {
                "blend": {
                    "id": "blend_abc",
                    "name": "Alex + Sam",
                    "taste_match": 88,
                    "track_attributions": {
                        "t1": {
                            "category": "overlap",
                            "user_ids": [1, 2],
                            "users": [{"id": 1, "username": "alex"}]
                        }
                    },
                    "story": {
                        "taste_match": 88,
                        "vibe": "cosmic_wavelength",
                        "shared_genres": ["Electronic"]
                    }
                }
            }
        """.trimIndent()
        val blend = NetworkJson.decodeFromString(BlendWrapperDto.serializer(), rawBlend).blend!!.toModel()
        assertEquals(BlendTrackAttribution.CATEGORY_OVERLAP, blend.trackAttributions["t1"]?.category)
        assertEquals(listOf("Electronic"), blend.story.sharedGenres)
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
