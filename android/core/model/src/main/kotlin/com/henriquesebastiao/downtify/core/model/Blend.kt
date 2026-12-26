package com.henriquesebastiao.downtify.core.model

/** Per-track contributor attribution inside an automatic Duo or Group Blend. */
data class BlendTrackAttribution(
    val category: String = CATEGORY_OVERLAP,
    val userIds: List<Int> = emptyList(),
    val users: List<InviteUserSummary> = emptyList(),
) {
    val contributorNames: String
        get() = formatMemberNames(users, maxShown = 3)

    companion object {
        const val CATEGORY_OVERLAP = "overlap"
        const val CATEGORY_BRIDGE = "bridge"
        const val CATEGORY_DISCOVERY = "discovery"
    }
}

/** The song that best connects every participant in a Blend's Taste Match story. */
data class BlendUnitingTrack(
    val trackId: String = "",
    val file: String = "",
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val category: String = BlendTrackAttribution.CATEGORY_OVERLAP,
    val users: List<InviteUserSummary> = emptyList(),
)

/** Pairwise compatibility percentage for a 3-10 participant Group Blend. */
data class BlendPairScore(
    val userA: InviteUserSummary,
    val userB: InviteUserSummary,
    val tasteMatch: Int,
)

/** Each participant's top genre/artist and track count contributed to the Blend. */
data class BlendMemberFlavor(
    val user: InviteUserSummary,
    val topGenre: String = "",
    val topArtist: String = "",
    val tracksContributed: Int = 0,
)

/** Spotify Wrapped-style Taste Match story card generated for a Blend. */
data class BlendTasteStory(
    val tasteMatch: Int = 0,
    val vibe: String = "",
    val unitingTrack: BlendUnitingTrack? = null,
    val sharedGenres: List<String> = emptyList(),
    val sharedArtists: List<String> = emptyList(),
    val pairScores: List<BlendPairScore> = emptyList(),
    val memberFlavors: List<BlendMemberFlavor> = emptyList(),
    val overlapCount: Int = 0,
    val bridgeCount: Int = 0,
    val discoveryCount: Int = 0,
)

/** An automated Duo or Group Blend playlist (2 to 10 participants). */
data class BlendPlaylist(
    val id: String,
    val name: String,
    val playlistName: String = name,
    val tasteMatch: Int = 0,
    val memberCount: Int = 0,
    val maxMembers: Int = MAX_MEMBERS,
    val canInviteMore: Boolean = true,
    val members: List<InviteUserSummary> = emptyList(),
    val trackCount: Int = 0,
    val trackIds: List<String> = emptyList(),
    val trackAttributions: Map<String, BlendTrackAttribution> = emptyMap(),
    val unitingTrack: BlendUnitingTrack? = null,
    val story: BlendTasteStory = BlendTasteStory(),
) {
    val memberNamesLabel: String
        get() = formatMemberNames(members, maxShown = 4)

    fun effectiveTasteMatch(): Int =
        if (story.tasteMatch > 0) story.tasteMatch else tasteMatch

    fun effectiveUnitingTrack(): BlendUnitingTrack? =
        story.unitingTrack ?: unitingTrack

    fun formatShareCard(
        tasteMatchFormatted: String,
        unitingLabel: String,
        genresLabel: String,
    ): String {
        val lines = mutableListOf("$name · $tasteMatchFormatted")
        if (memberNamesLabel.isNotBlank()) {
            lines += memberNamesLabel
        }
        effectiveUnitingTrack()?.takeIf { it.title.isNotBlank() }?.let { song ->
            val label = if (song.artist.isNotBlank()) "${song.artist} — ${song.title}" else song.title
            lines += "$unitingLabel: $label"
        }
        if (story.sharedGenres.isNotEmpty()) {
            lines += "$genresLabel: ${story.sharedGenres.joinToString(", ")}"
        }
        return lines.joinToString("\n")
    }

    companion object {
        const val MAX_MEMBERS = 10
    }
}

fun formatMemberNames(users: List<InviteUserSummary>, maxShown: Int = 3): String {
    val names = users.map { it.displayLabel }.filter { it.isNotBlank() }
    if (names.isEmpty()) return ""
    return if (names.size <= maxShown) {
        names.joinToString(" + ")
    } else {
        "${names.take(maxShown).joinToString(" + ")} +${names.size - maxShown}"
    }
}
