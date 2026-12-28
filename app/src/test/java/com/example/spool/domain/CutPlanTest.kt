package com.example.spool.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CutPlanTest {
    private val total = 200_000L

    @Test
    fun `keeping a part gives one piece`() {
        assertEquals(
            listOf(CutRange(10_000, 50_000)),
            CutPlan.pieces(CutMode.KEEP, 10_000, 50_000, total)
        )
    }

    @Test
    fun `removing a middle part joins the two sides`() {
        assertEquals(
            listOf(CutRange(0, 10_000), CutRange(50_000, total)),
            CutPlan.pieces(CutMode.REMOVE, 10_000, 50_000, total)
        )
    }

    @Test
    fun `removing from the start leaves only the end`() {
        assertEquals(
            listOf(CutRange(30_000, total)),
            CutPlan.pieces(CutMode.REMOVE, 0, 30_000, total)
        )
    }

    @Test
    fun `removing to the end leaves only the start`() {
        assertEquals(
            listOf(CutRange(0, 150_000)),
            CutPlan.pieces(CutMode.REMOVE, 150_000, total, total)
        )
    }

    @Test
    fun `positions outside the file are tidied`() {
        assertEquals(
            listOf(CutRange(0, total)),
            CutPlan.pieces(CutMode.KEEP, -5, 999_999, total)
        )
    }

    @Test
    fun `a cut must remove something and keep enough`() {
        assertTrue(CutPlan.isValid(CutPlan.pieces(CutMode.KEEP, 10_000, 50_000, total), total))
        assertTrue(CutPlan.isValid(CutPlan.pieces(CutMode.REMOVE, 10_000, 50_000, total), total))
        // nothing is cut away
        assertFalse(CutPlan.isValid(CutPlan.pieces(CutMode.KEEP, 0, total, total), total))
        // nothing is left
        assertFalse(CutPlan.isValid(CutPlan.pieces(CutMode.REMOVE, 0, total, total), total))
        // under a second is left
        assertFalse(CutPlan.isValid(CutPlan.pieces(CutMode.KEEP, 10_000, 10_500, total), total))
    }

    @Test
    fun `kept time adds up`() {
        val pieces = CutPlan.pieces(CutMode.REMOVE, 10_000, 50_000, total)
        assertEquals(160_000L, CutPlan.keptMs(pieces))
    }

    @Test
    fun `times show minutes, seconds and tenths`() {
        assertEquals("1:23.4", ClockFormat.withTenths(83_450))
        assertEquals("1:02:03.0", ClockFormat.withTenths(3_723_000))
        assertEquals("0:59.9", ClockFormat.withTenths(59_999))
        assertEquals("0:00.0", ClockFormat.withTenths(-5))
    }
}