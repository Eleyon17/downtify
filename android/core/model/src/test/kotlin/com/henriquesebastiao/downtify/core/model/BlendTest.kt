package com.henriquesebastiao.downtify.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BlendTest {
    private val alex = InviteUserSummary(id = 1, username = "alex", displayName = "Alex")
    private val sam = InviteUserSummary(id = 2, username = "sam", displayName = "")
    private val riley = InviteUserSummary(id = 3, username = "riley", displayName = "Riley")
    private val jordan = InviteUserSummary(id = 4, username = "jordan", displayName = "Jordan")

    @Test
    fun formatsDuoAndGroupMemberNames() {
        assertEquals("Alex + sam", formatMemberNames(listOf(alex, sam), maxShown = 3))
        assertEquals(
            "Alex + sam + Riley +1",
            formatMemberNames(listOf(alex, sam, riley, jordan), maxShown = 3),
        )
    }

    @Test
    fun formatsShareableTasteMatchStoryCard() {
        val blend = BlendPlaylist(
            id = "blend_1",
            name = "Weekend Mix",
            tasteMatch = 84,
            members = listOf(alex, sam),
            story = BlendTasteStory(
                tasteMatch = 91,
                unitingTrack = BlendUnitingTrack(
                    trackId = "trk_1",
                    title = "One More Time",
                    artist = "Daft Punk",
                    users = listOf(alex, sam),
                ),
                sharedGenres = listOf("Electronic", "House"),
            ),
        )

        assertEquals(91, blend.effectiveTasteMatch())
        val card = blend.formatShareCard(
            tasteMatchFormatted = "91% Taste Match",
            unitingLabel = "Song That Unites You",
            genresLabel = "Shared genres",
        )
        assertTrue(card.contains("Weekend Mix · 91% Taste Match"))
        assertTrue(card.contains("Alex + sam"))
        assertTrue(card.contains("Song That Unites You: Daft Punk — One More Time"))
        assertTrue(card.contains("Shared genres: Electronic, House"))
    }
}
