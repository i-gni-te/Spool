package com.example.spool.data

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy

data class ArtistCount(val name: String, val total: Int)

/** A movie or episode that was left part-way, with how far you got. */
data class ResumeVideo(
    @Embedded val item: MediaItemEntity,
    val positionMs: Long,
    val watchDurationMs: Long
)

@Dao
interface MediaDao {
    @Query("SELECT * FROM media_items WHERE searchKey LIKE '%' || :query || '%' ORDER BY artist, title")
    fun search(query: String): Flow<List<MediaItemEntity>>

    @Query("SELECT * FROM media_items WHERE searchKey LIKE '%' || :query || '%'")
    suspend fun searchOnce(query: String): List<MediaItemEntity>

    @Query("SELECT * FROM media_items ORDER BY artist, title")
    fun all(): Flow<List<MediaItemEntity>>

    @Query("SELECT * FROM media_items")
    suspend fun allOnce(): List<MediaItemEntity>

    @Query(
        "SELECT artist AS name, COUNT(*) AS total FROM media_items " +
                "WHERE artist != 'Unknown artist' AND kind != 2 " +
                "GROUP BY artist ORDER BY total DESC, name LIMIT :limit"
    )
    fun topArtists(limit: Int): Flow<List<ArtistCount>>

    @Query("SELECT COUNT(*) FROM media_items")
    fun count(): Flow<Int>

    @Query("SELECT * FROM media_items WHERE uri = :uri LIMIT 1")
    suspend fun byUri(uri: String): MediaItemEntity?
    @Query("SELECT uri FROM media_items")
    suspend fun allUris(): List<String>

    @Upsert
    suspend fun upsertAll(items: List<MediaItemEntity>)

    @Query("DELETE FROM media_items WHERE uri IN (:uris)")
    suspend fun deleteByUris(uris: List<String>)

    @Query("SELECT * FROM media_items WHERE uri IN (:uris)")
    suspend fun byUris(uris: List<String>): List<MediaItemEntity>

    @Query("UPDATE media_items SET kind = :kind WHERE uri = :uri")
    suspend fun updateKind(uri: String, kind: Int)

    @Upsert
    suspend fun putOverride(entry: KindOverride)

    @Query("SELECT * FROM kind_overrides")
    suspend fun allOverrides(): List<KindOverride>

    @Query("DELETE FROM kind_overrides WHERE uri IN (:uris)")
    suspend fun deleteOverrides(uris: List<String>)

    @Query("INSERT OR IGNORE INTO play_stats (uri, plays, lastPlayedAt) VALUES (:uri, 0, 0)")
    suspend fun ensureStat(uri: String)

    @Query("UPDATE play_stats SET plays = plays + 1, lastPlayedAt = :now WHERE uri = :uri")
    suspend fun bumpStat(uri: String, now: Long)

    @Query(
        "SELECT m.* FROM media_items m JOIN play_stats s ON s.uri = m.uri " +
                "WHERE s.lastPlayedAt > 0 AND m.kind != 2 " +
                "ORDER BY s.lastPlayedAt DESC LIMIT :limit"
    )
    fun recentlyPlayed(limit: Int): Flow<List<MediaItemEntity>>

    @Query(
        "SELECT m.*, s.plays AS plays FROM media_items m JOIN play_stats s ON s.uri = m.uri " +
                "WHERE s.plays > 0 AND m.kind != 2 " +
                "ORDER BY s.plays DESC, s.lastPlayedAt DESC LIMIT :limit"
    )
    fun mostPlayed(limit: Int): Flow<List<PlayedTrack>>
    @Upsert
    suspend fun putWatchPosition(entry: WatchPosition)

    @Query("DELETE FROM watch_positions WHERE uri = :uri")
    suspend fun clearWatchPosition(uri: String)

    @Query("SELECT * FROM watch_positions WHERE uri = :uri LIMIT 1")
    suspend fun watchPosition(uri: String): WatchPosition?

    @Query("SELECT * FROM play_stats")
    fun allStats(): Flow<List<PlayStat>>

    @Query("SELECT * FROM play_stats")
    suspend fun allStatsOnce(): List<PlayStat>

    @Query(
        "SELECT m.*, w.positionMs AS positionMs, w.durationMs AS watchDurationMs " +
                "FROM media_items m JOIN watch_positions w ON w.uri = m.uri " +
                "WHERE m.kind IN (3, 4) AND w.positionMs > 5000 " +
                "ORDER BY w.updatedAt DESC LIMIT :limit"
    )
    fun continueWatching(limit: Int): Flow<List<ResumeVideo>>
    @Upsert
    suspend fun putSubtitle(entry: SubtitleFile)

    @Query("SELECT * FROM subtitle_files WHERE videoUri = :uri LIMIT 1")
    suspend fun subtitleFor(uri: String): SubtitleFile?

    @Query("SELECT * FROM subtitle_files")
    suspend fun allSubtitles(): List<SubtitleFile>

    @Query("SELECT uri FROM favorites")
    fun favoriteUris(): Flow<List<String>>

    @Query("SELECT uri FROM favorites")
    suspend fun favoriteUrisOnce(): List<String>

    @Upsert
    suspend fun putFavorite(entry: Favorite)

    @Query("DELETE FROM favorites WHERE uri = :uri")
    suspend fun removeFavorite(uri: String)

    @Query("DELETE FROM favorites WHERE uri IN (:uris)")
    suspend fun deleteFavorites(uris: List<String>)

    @Upsert
    suspend fun putLyrics(entry: LyricsEntry)

    @Query("SELECT * FROM lyrics WHERE uri = :uri LIMIT 1")
    fun lyricsFlow(uri: String): Flow<LyricsEntry?>

    @Query("DELETE FROM lyrics WHERE uri = :uri")
    suspend fun deleteLyrics(uri: String)

    @Query("SELECT uri FROM lyrics")
    suspend fun lyricsUris(): List<String>

    @Query("DELETE FROM lyrics WHERE uri IN (:uris)")
    suspend fun deleteLyricsFor(uris: List<String>)

    @Upsert
    suspend fun putNameOverride(entry: NameOverride)

    @Query("SELECT * FROM name_overrides")
    suspend fun allNameOverrides(): List<NameOverride>

    @Query("DELETE FROM name_overrides WHERE uri = :uri")
    suspend fun removeNameOverride(uri: String)

    @Query("DELETE FROM name_overrides WHERE uri IN (:uris)")
    suspend fun deleteNameOverrides(uris: List<String>)

    // ----- Play history and clean-up notes -----

    @Insert
    suspend fun addPlayEvent(event: PlayEvent)

    @Query("SELECT COUNT(*) FROM play_events WHERE uri = :uri AND playedAt >= :since")
    suspend fun playsSince(uri: String, since: Long): Int

    @Query("SELECT uri, COUNT(*) AS plays FROM play_events WHERE playedAt >= :since GROUP BY uri")
    suspend fun playCountsSince(since: Long): List<UriCount>

    @Query("DELETE FROM play_events WHERE playedAt < :before")
    suspend fun pruneEvents(before: Long)

    @Query("DELETE FROM play_events WHERE uri IN (:uris)")
    suspend fun deleteEventsFor(uris: List<String>)

    @Query("SELECT * FROM song_habits WHERE uri = :uri LIMIT 1")
    suspend fun habit(uri: String): SongHabit?

    @Query("SELECT * FROM song_habits")
    suspend fun allHabits(): List<SongHabit>

    @Upsert
    suspend fun putHabit(habit: SongHabit)

    @Query("DELETE FROM song_habits WHERE uri IN (:uris)")
    suspend fun deleteHabits(uris: List<String>)

    @Query("SELECT COUNT(*) FROM favorites WHERE uri = :uri")
    suspend fun favoriteCount(uri: String): Int

    // ----- Playlists -----

    @Query(
        """SELECT p.id AS id, p.name AS name, COUNT(i.uri) AS songCount,
       (SELECT uri FROM playlist_items WHERE playlistId = p.id ORDER BY position LIMIT 1) AS coverUri
       FROM playlists p LEFT JOIN playlist_items i ON i.playlistId = p.id
       GROUP BY p.id ORDER BY p.name COLLATE NOCASE"""
    )
    fun playlistsWithCount(): Flow<List<PlaylistSummary>>

    @Query("SELECT * FROM playlist_items WHERE playlistId = :id ORDER BY position")
    fun playlistItems(id: Long): Flow<List<PlaylistItem>>

    @Query("SELECT * FROM playlist_items WHERE playlistId = :id ORDER BY position")
    suspend fun playlistItemsOnce(id: Long): List<PlaylistItem>

    @Query("SELECT playlistId FROM playlist_items WHERE uri = :uri")
    fun playlistIdsFor(uri: String): Flow<List<Long>>

    @Query("SELECT DISTINCT uri FROM playlist_items")
    suspend fun playlistMemberUris(): List<String>

    @Query("SELECT COUNT(*) FROM playlist_items WHERE uri = :uri")
    suspend fun playlistCountFor(uri: String): Int

    @Query("SELECT COALESCE(MAX(position), -1) FROM playlist_items WHERE playlistId = :id")
    suspend fun maxPosition(id: Long): Int

    @Insert
    suspend fun insertPlaylist(playlist: Playlist): Long

    @Query("UPDATE playlists SET name = :name, updatedAt = :now WHERE id = :id")
    suspend fun renamePlaylist(id: Long, name: String, now: Long)

    @Query("UPDATE playlists SET updatedAt = :now WHERE id = :id")
    suspend fun touchPlaylist(id: Long, now: Long)

    @Query("DELETE FROM playlists WHERE id = :id")
    suspend fun deletePlaylist(id: Long)

    @Query("DELETE FROM playlist_items WHERE playlistId = :id")
    suspend fun deletePlaylistItems(id: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addPlaylistItem(item: PlaylistItem)

    @Upsert
    suspend fun putPlaylistItems(items: List<PlaylistItem>)

    @Query("DELETE FROM playlist_items WHERE playlistId = :id AND uri = :uri")
    suspend fun removePlaylistItem(id: Long, uri: String)

    @Query("DELETE FROM playlist_items WHERE uri IN (:uris)")
    suspend fun deletePlaylistItemsFor(uris: List<String>)

}