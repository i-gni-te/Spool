package com.example.spool.domain

import java.util.Locale

enum class CutMode { KEEP, REMOVE }

data class CutRange(val startMs: Long, val endMs: Long) {
    val lengthMs: Long get() = endMs - startMs
}

object CutPlan {
    /** The two handles can't be closer than this. */
    const val MIN_GAP_MS = 500L

    /** The new file must keep at least this much. */
    const val MIN_KEEP_MS = 1_000L

    /** The pieces of the original that end up in the new file, in order. */
    fun pieces(mode: CutMode, startMs: Long, endMs: Long, durationMs: Long): List<CutRange> {
        if (durationMs <= 0L) return emptyList()
        val s = startMs.coerceIn(0L, durationMs)
        val e = endMs.coerceIn(s, durationMs)
        val result = when (mode) {
            CutMode.KEEP -> listOf(CutRange(s, e))
            CutMode.REMOVE -> listOf(CutRange(0L, s), CutRange(e, durationMs))
        }
        return result.filter { it.lengthMs > 0L }
    }

    fun keptMs(pieces: List<CutRange>): Long = pieces.sumOf { it.lengthMs }

    /** There is enough left, and something is really cut away. */
    fun isValid(pieces: List<CutRange>, durationMs: Long): Boolean {
        val kept = keptMs(pieces)
        return pieces.isNotEmpty() && kept >= MIN_KEEP_MS && kept < durationMs
    }
}

object ClockFormat {
    /** 83_450 gives "1:23.4" and 3_723_000 gives "1:02:03.0". */
    fun withTenths(ms: Long): String {
        val total = ms.coerceAtLeast(0L)
        val tenths = (total % 1000) / 100
        val seconds = (total / 1000) % 60
        val minutes = (total / 60_000) % 60
        val hours = total / 3_600_000
        return if (hours > 0) {
            "%d:%02d:%02d.%d".format(Locale.US, hours, minutes, seconds, tenths)
        } else {
            "%d:%02d.%d".format(Locale.US, minutes, seconds, tenths)
        }
    }
}