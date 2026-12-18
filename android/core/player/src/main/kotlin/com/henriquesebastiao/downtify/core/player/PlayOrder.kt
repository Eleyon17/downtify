package com.henriquesebastiao.downtify.core.player

import androidx.media3.common.Player
import androidx.media3.common.Timeline

/** The order a [Player] will play its items in, which isn't index order when shuffle is on. */
internal object PlayOrder {
    /** Bounded look-ahead, including the current entry, following shuffle and repeat without cycling. */
    fun ahead(player: Player, count: Int): List<Int> {
        val timeline = player.currentTimeline
        if (timeline.isEmpty || count <= 0) return emptyList()
        val visited = BooleanArray(timeline.windowCount)
        val result = ArrayList<Int>(minOf(count, timeline.windowCount))
        var index = player.currentMediaItemIndex
        while (index in visited.indices && !visited[index] && result.size < count) {
            visited[index] = true
            result += index
            index = timeline.getNextWindowIndex(index, player.repeatMode, player.shuffleModeEnabled)
        }
        return result
    }

    /** The current item and everything after it, as it will play (repeat aside). */
    fun fromCurrent(player: Player): List<Int> {
        val timeline = player.currentTimeline
        if (timeline.isEmpty) return emptyList()
        return walk(timeline, player.currentMediaItemIndex, player.shuffleModeEnabled)
    }

    /** Every item in shuffled order, from the first. */
    fun shuffled(timeline: Timeline): List<Int> =
        if (timeline.isEmpty) emptyList() else walk(timeline, timeline.getFirstWindowIndex(true), true)

    private fun walk(timeline: Timeline, from: Int, shuffle: Boolean): List<Int> {
        val visited = BooleanArray(timeline.windowCount)
        val order = ArrayList<Int>(timeline.windowCount)
        var index = from
        while (index in visited.indices && !visited[index] && order.size < timeline.windowCount) {
            visited[index] = true
            order += index
            index = timeline.getNextWindowIndex(index, Player.REPEAT_MODE_OFF, shuffle)
        }
        return order
    }
}
