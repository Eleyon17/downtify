package com.henriquesebastiao.downtify.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class UserProfileTest {
    @Test
    fun displayLabelAndInitialPreferDisplayNameThenUsername() {
        val withDisplay = UserProfile(id = 1, username = "alex99", displayName = "Alex Rivera")
        assertEquals("Alex Rivera", withDisplay.displayLabel)
        assertEquals("A", withDisplay.initial)

        val usernameOnly = UserProfile(id = 2, username = "sam", displayName = "  ")
        assertEquals("sam", usernameOnly.displayLabel)
        assertEquals("S", usernameOnly.initial)

        val blank = UserProfile()
        assertEquals("", blank.displayLabel)
        assertEquals("?", blank.initial)
    }

    @Test
    fun badgeCountRespectsNotificationsToggle() {
        val enabled = InvitePreferences(inviteNotifications = true)
        assertEquals(3, enabled.badgeCount(unreadCount = 3, pendingCount = 5))
        assertEquals(2, enabled.badgeCount(unreadCount = 0, pendingCount = 2))

        val disabled = InvitePreferences(inviteNotifications = false)
        assertEquals(0, disabled.badgeCount(unreadCount = 3, pendingCount = 5))
    }
}
