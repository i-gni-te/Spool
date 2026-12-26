package com.example.spool.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "playlists")
data class Playlist(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Long,
    val updatedAt: Long
)

/** One song in a playlist. [position] is its place in the order the user arranged. */
@Entity(
    tableName = "playlist_items",
    primaryKeys = ["playlistId", "uri"],
    indices = [Index("uri")]
)
data class PlaylistItem(
    val playlistId: Long,
    val uri: String,
    val position: Int,
    val addedAt: Long
)

/** A playlist with its song count and the first song (for its cover). A query result. */
data class PlaylistSummary(
    val id: Long,
    val name: String,
    val songCount: Int,
    val coverUri: String?
)