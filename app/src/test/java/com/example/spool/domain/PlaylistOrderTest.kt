package com.example.spool.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class PlaylistOrderTest {
    private val list = listOf("a", "b", "c", "d")

    @Test
    fun `an item moves up and down one place`() {
        assertEquals(listOf("a", "c", "b", "d"), PlaylistOrder.move(list, 2, -1))
        assertEquals(listOf("a", "c", "b", "d"), PlaylistOrder.move(list, 1, 1))
    }

    @Test
    fun `moving past either end stops at the end`() {
        assertEquals(list, PlaylistOrder.move(list, 0, -1))
        assertEquals(list, PlaylistOrder.move(list, 3, 1))
        assertEquals(listOf("d", "a", "b", "c"), PlaylistOrder.move(list, 3, -10))
    }

    @Test
    fun `an index outside the list changes nothing`() {
        assertEquals(list, PlaylistOrder.move(list, 9, 1))
        assertEquals(list, PlaylistOrder.move(list, -1, 1))
    }

    @Test
    fun `names are tidied`() {
        assertEquals("Late night", PlaylistOrder.cleanName("  Late   night  "))
        assertEquals("", PlaylistOrder.cleanName("   "))
        assertEquals(60, PlaylistOrder.cleanName("x".repeat(100)).length)
    }
}