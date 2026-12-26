package com.example.spool.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HabitsTest {
    private val day = Habits.DAY_MS

    @Test
    fun `skipping in the first 30 seconds counts`() {
        assertTrue(Habits.isEarlySkip(10_000, 200_000))
        assertFalse(Habits.isEarlySkip(45_000, 200_000))
    }

    @Test
    fun `a short song counts as skipped before its halfway point`() {
        assertTrue(Habits.isEarlySkip(10_000, 40_000))
        assertFalse(Habits.isEarlySkip(25_000, 40_000))
    }

    @Test
    fun `a song of unknown length is never judged`() {
        assertFalse(Habits.isEarlySkip(1_000, 0))
    }

    @Test
    fun `a skipped song is due after 30 days, not before`() {
        val first = 5 * day
        assertFalse(Habits.isDue(first, first + 29 * day))
        assertTrue(Habits.isDue(first, first + Habits.SKIP_DELETE_DAYS * day))
        assertFalse(Habits.isDue(0L, 99 * day)) // not on the list at all
    }

    @Test
    fun `days left round up and stop at zero`() {
        val first = day
        assertEquals(1, Habits.daysLeft(first, first + 29 * day + 1))
        assertEquals(30, Habits.daysLeft(first, first))
        assertEquals(0, Habits.daysLeft(first, first + 31 * day))
    }

    @Test
    fun `playing on repeat or often earns a heart`() {
        assertTrue(Habits.shouldAutoFavorite(playsLastDay = 3, playsLastFortnight = 3))
        assertTrue(Habits.shouldAutoFavorite(playsLastDay = 1, playsLastFortnight = 5))
        assertFalse(Habits.shouldAutoFavorite(playsLastDay = 2, playsLastFortnight = 4))
        assertFalse(Habits.shouldAutoFavorite(0, 0))
    }

    @Test
    fun `a rarely played song needs a long enough history`() {
        val now = 500 * day
        val old = now - (Habits.RARE_DAYS + 5) * day
        assertTrue(Habits.isRarelyPlayed(addedAt = old, trackingSince = old, playsInPeriod = 0, now = now))
        assertTrue(Habits.isRarelyPlayed(old, old, playsInPeriod = 1, now = now))
        assertFalse(Habits.isRarelyPlayed(old, old, playsInPeriod = 2, now = now))
    }

    @Test
    fun `new songs and a new install give no false alarms`() {
        val now = 500 * day
        val old = now - (Habits.RARE_DAYS + 5) * day
        // Cue only started watching 10 days ago
        assertFalse(Habits.isRarelyPlayed(addedAt = old, trackingSince = now - 10 * day, playsInPeriod = 0, now = now))
        // The song itself was added 5 days ago
        assertFalse(Habits.isRarelyPlayed(addedAt = now - 5 * day, trackingSince = old, playsInPeriod = 0, now = now))
    }
}