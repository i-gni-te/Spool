package com.example.spool.domain

import com.example.spool.data.MediaItemEntity

data class SkippedSong(
    val item: MediaItemEntity,
    val skips: Int,
    val firstSkipAt: Long,
    val lastSkipAt: Long
)

data class RareSong(
    val item: MediaItemEntity,
    val plays: Int,
    val lastPlayedAt: Long
)

data class CleanupState(
    val skipped: List<SkippedSong> = emptyList(),
    val rare: List<RareSong> = emptyList()
) {
    /** Skipped songs whose 30 days are up. */
    fun dueCount(now: Long): Int = skipped.count { Habits.isDue(it.firstSkipAt, now) }

    fun without(uris: Set<String>): CleanupState = CleanupState(
        skipped.filter { it.item.uri !in uris },
        rare.filter { it.item.uri !in uris }
    )
}