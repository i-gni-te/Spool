package com.example.spool.domain

import kotlin.math.ceil

/** The rules behind smart clean-up. Change the numbers here to tune it. */
object Habits {
    const val HOUR_MS = 3_600_000L
    const val DAY_MS = 86_400_000L

    /** Next within this long (or the first half of a short song) counts as a skip. */
    const val EARLY_SKIP_MS = 30_000L

    /** A skipped song is offered for deletion this many days after its first skip. */
    const val SKIP_DELETE_DAYS = 30

    /** Played this many times in [REPEAT_HOURS], or [OFTEN_PLAYS] times in [OFTEN_DAYS]: hearted. */
    const val REPEAT_PLAYS = 3
    const val REPEAT_HOURS = 24
    const val OFTEN_PLAYS = 5
    const val OFTEN_DAYS = 14

    /** Played this few times in this many days: suggested for review. */
    const val RARE_MAX_PLAYS = 1
    const val RARE_DAYS = 60

    /** Keep protects a song from suggestions for this long. */
    const val KEEP_DAYS = 180

    /** Play history older than this is forgotten. */
    const val HISTORY_DAYS = 180

    /** True if the user pressed Next early. A song of unknown length is never judged. */
    fun isEarlySkip(positionMs: Long, durationMs: Long): Boolean {
        if (durationMs <= 0L) return false
        return positionMs < minOf(EARLY_SKIP_MS, durationMs / 2)
    }

    fun deleteDueAt(firstSkipAt: Long): Long = firstSkipAt + SKIP_DELETE_DAYS * DAY_MS

    fun isDue(firstSkipAt: Long, now: Long): Boolean =
        firstSkipAt > 0L && now >= deleteDueAt(firstSkipAt)

    /** Whole days left before a skipped song is due, rounded up. Zero once it's due. */
    fun daysLeft(firstSkipAt: Long, now: Long): Int {
        val remaining = deleteDueAt(firstSkipAt) - now
        return if (remaining <= 0L) 0 else ceil(remaining.toDouble() / DAY_MS).toInt()
    }

    fun shouldAutoFavorite(playsLastDay: Int, playsLastFortnight: Int): Boolean =
        playsLastDay >= REPEAT_PLAYS || playsLastFortnight >= OFTEN_PLAYS

    /**
     * A song to review: Cue has known about it for [RARE_DAYS] (counting from when it started
     * watching, so there's no false alarm for songs that were already there), and it hardly played.
     */
    fun isRarelyPlayed(addedAt: Long, trackingSince: Long, playsInPeriod: Int, now: Long): Boolean {
        val knownSince = maxOf(addedAt, trackingSince)
        return now - knownSince >= RARE_DAYS * DAY_MS && playsInPeriod <= RARE_MAX_PLAYS
    }
}