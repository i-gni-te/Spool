package com.example.spool.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** One counted play of a song. Kept for about six months. */
@Entity(tableName = "play_events", indices = [Index("uri"), Index("playedAt")])
data class PlayEvent(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uri: String,
    val playedAt: Long
)

/** What Cue has noticed about a song. [firstSkipAt] above 0 means it is on the to-delete list. */
@Entity(tableName = "song_habits")
data class SongHabit(
    @PrimaryKey val uri: String,
    val skips: Int = 0,
    val firstSkipAt: Long = 0L,
    val lastSkipAt: Long = 0L,
    /** The user chose Keep: leave this song out of suggestions until this time. */
    val keepUntil: Long = 0L,
    /** The user removed its heart: never add it to favorites automatically again. */
    val noAutoFavorite: Boolean = false
)

/** A song and how many times it played in some period (a query result). */
data class UriCount(val uri: String, val plays: Int)