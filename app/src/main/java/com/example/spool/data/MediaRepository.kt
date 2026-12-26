package com.example.spool.data

import com.example.spool.domain.CleanupState
import com.example.spool.domain.Habits
import com.example.spool.domain.PlaylistOrder
import com.example.spool.domain.RareSong
import com.example.spool.domain.SkippedSong
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class MediaRepository(
    private val dao: MediaDao,
    private val scanner: MediaScanner
) {
    val count: Flow<Int> = dao.count()

    fun topArtists(limit: Int = 12): Flow<List<ArtistCount>> = dao.topArtists(limit)

    fun search(query: String): Flow<List<MediaItemEntity>> {
        val q = TextNormalizer.normalize(query)
        return if (q.isEmpty()) dao.all() else dao.search(q)
    }

    suspend fun searchOnce(query: String): List<MediaItemEntity> {
        val q = TextNormalizer.normalize(query)
        return if (q.isEmpty()) dao.allOnce() else dao.searchOnce(q)
    }

    suspend fun byUri(uri: String): MediaItemEntity? = dao.byUri(uri)

    suspend fun byUris(uris: List<String>): List<MediaItemEntity> =
        uris.chunked(500).flatMap { dao.byUris(it) }

    suspend fun remove(uri: String) {
        dao.deleteByUris(listOf(uri))
        dao.removeFavorite(uri)
        dao.deleteLyrics(uri)
        dao.removeNameOverride(uri)
        dao.deleteHabits(listOf(uri))
        dao.deleteEventsFor(listOf(uri))
        dao.deletePlaylistItemsFor(listOf(uri))
    }

    /** The user moved a video between kinds. Survives rescans. */
    suspend fun setKind(uri: String, kind: Int) {
        dao.putOverride(KindOverride(uri, kind))
        dao.updateKind(uri, kind)
    }

    /**
     * The file was renamed: remember the new name so Cue shows it whatever the tags say,
     * and update the list straight away instead of waiting for the next scan.
     */
    suspend fun applyRename(uri: String, title: String, artist: String?) {
        val name = NameOverride(uri, title, artist)
        dao.putNameOverride(name)
        val current = dao.byUri(uri) ?: return
        dao.upsertAll(listOf(renamed(current, name)))
    }

    private fun renamed(item: MediaItemEntity, name: NameOverride): MediaItemEntity {
        val artist = name.artist ?: item.artist
        val artistForKey = artist.takeIf { it != MediaScanner.UNKNOWN_ARTIST }
        return item.copy(
            title = name.title,
            artist = artist,
            searchKey = TextNormalizer.normalize(
                listOfNotNull(artistForKey, name.title).joinToString(" ")
            )
        )
    }

    // ----- Play history -----

    fun recentlyPlayed(limit: Int = 12): Flow<List<MediaItemEntity>> = dao.recentlyPlayed(limit)

    fun mostPlayed(limit: Int = 12): Flow<List<PlayedTrack>> = dao.mostPlayed(limit)

    /** A song was really listened to (30 seconds, or half of a short one). */
    suspend fun recordPlay(uri: String, now: Long = System.currentTimeMillis()) {
        dao.ensureStat(uri)
        dao.bumpStat(uri, now)
        dao.addPlayEvent(PlayEvent(uri = uri, playedAt = now))
        // Listening through a song you once skipped means you changed your mind
        dao.habit(uri)?.takeIf { it.firstSkipAt > 0L }?.let {
            dao.putHabit(it.copy(skips = 0, firstSkipAt = 0L, lastSkipAt = 0L))
        }
    }

    val playStats: Flow<List<PlayStat>> = dao.allStats()

    suspend fun statsMap(): Map<String, PlayStat> = dao.allStatsOnce().associateBy { it.uri }

    // ----- Smart clean-up -----

    /** The user pressed Next early in a song: put it on the to-delete list. */
    suspend fun recordSkip(uri: String, now: Long = System.currentTimeMillis()) {
        if (dao.favoriteCount(uri) > 0) return // hearted songs are never listed
        if (dao.playlistCountFor(uri) > 0) return // nor are songs in a playlist
        val habit = dao.habit(uri) ?: SongHabit(uri)
        if (habit.keepUntil > now) return // the user chose Keep
        dao.putHabit(
            habit.copy(
                skips = habit.skips + 1,
                firstSkipAt = if (habit.firstSkipAt > 0L) habit.firstSkipAt else now,
                lastSkipAt = now
            )
        )
    }

    /** Songs the user wants to keep: off both lists, and left alone for six months. */
    suspend fun keepSongs(uris: List<String>, now: Long = System.currentTimeMillis()) {
        val until = now + Habits.KEEP_DAYS * Habits.DAY_MS
        uris.forEach { uri ->
            val habit = dao.habit(uri) ?: SongHabit(uri)
            dao.putHabit(habit.copy(skips = 0, firstSkipAt = 0L, lastSkipAt = 0L, keepUntil = until))
        }
    }

    /**
     * After a counted play: a song played on repeat, or often, is hearted for the user.
     * Returns the title if it was just added, otherwise null.
     */
    suspend fun autoFavoriteIfHabit(uri: String, now: Long = System.currentTimeMillis()): String? {
        val item = dao.byUri(uri) ?: return null
        if (item.kind != MediaClassifier.SONG) return null
        if (dao.favoriteCount(uri) > 0) return null
        val habit = dao.habit(uri)
        if (habit?.noAutoFavorite == true) return null

        val lastDay = dao.playsSince(uri, now - Habits.REPEAT_HOURS * Habits.HOUR_MS)
        val lastFortnight = dao.playsSince(uri, now - Habits.OFTEN_DAYS * Habits.DAY_MS)
        if (!Habits.shouldAutoFavorite(lastDay, lastFortnight)) return null

        dao.putFavorite(Favorite(uri, now))
        if (habit != null && habit.firstSkipAt > 0L) {
            dao.putHabit(habit.copy(skips = 0, firstSkipAt = 0L, lastSkipAt = 0L))
        }
        return item.title
    }

    /** The to-delete list and the rarely played list, as they stand now. */
    suspend fun buildCleanup(trackingSince: Long, now: Long = System.currentTimeMillis()): CleanupState {
        val songs = dao.allOnce().filter { it.kind == MediaClassifier.SONG }
        val byUri = songs.associateBy { it.uri }
        val habits = dao.allHabits().associateBy { it.uri }
        val hearted = dao.favoriteUrisOnce().toHashSet()
        val inPlaylists = dao.playlistMemberUris().toHashSet()
        val recent = dao.playCountsSince(now - Habits.RARE_DAYS * Habits.DAY_MS)
            .associate { it.uri to it.plays }
        val stats = dao.allStatsOnce().associateBy { it.uri }

        val skipped = habits.values
            .filter { it.firstSkipAt > 0L && it.uri !in hearted && it.uri !in inPlaylists }
            .mapNotNull { h ->
                byUri[h.uri]?.let { SkippedSong(it, h.skips, h.firstSkipAt, h.lastSkipAt) }
            }
            .sortedBy { it.firstSkipAt }

        val skippedUris = skipped.mapTo(HashSet()) { it.item.uri }
        val rare = songs
            .filter { song ->
                song.uri !in hearted &&
                        song.uri !in inPlaylists &&
                        song.uri !in skippedUris &&
                        (habits[song.uri]?.keepUntil ?: 0L) <= now &&
                        Habits.isRarelyPlayed(song.addedAt, trackingSince, recent[song.uri] ?: 0, now)
            }
            .map { RareSong(it, recent[it.uri] ?: 0, stats[it.uri]?.lastPlayedAt ?: 0L) }
            .sortedWith(compareBy({ it.plays }, { it.lastPlayedAt }))

        return CleanupState(skipped, rare)
    }

    // ----- Watch positions, subtitles -----

    suspend fun saveWatchPosition(uri: String, positionMs: Long, durationMs: Long) =
        dao.putWatchPosition(WatchPosition(uri, positionMs, durationMs, System.currentTimeMillis()))

    suspend fun clearWatchPosition(uri: String) = dao.clearWatchPosition(uri)

    suspend fun watchPosition(uri: String): WatchPosition? = dao.watchPosition(uri)

    fun continueWatching(limit: Int = 10): Flow<List<ResumeVideo>> = dao.continueWatching(limit)

    suspend fun saveSubtitle(entry: SubtitleFile) = dao.putSubtitle(entry)

    suspend fun subtitleFor(videoUri: String): SubtitleFile? = dao.subtitleFor(videoUri)

    suspend fun allSubtitles(): List<SubtitleFile> = dao.allSubtitles()

    // ----- Favorites and lyrics -----

    val favorites: Flow<Set<String>> = dao.favoriteUris().map { it.toHashSet() }

    suspend fun favoriteUris(): Set<String> = dao.favoriteUrisOnce().toHashSet()

    suspend fun setFavorite(uri: String, favorite: Boolean) {
        if (favorite) {
            dao.putFavorite(Favorite(uri, System.currentTimeMillis()))
            // A loved song leaves the to-delete list
            dao.habit(uri)?.let {
                dao.putHabit(
                    it.copy(skips = 0, firstSkipAt = 0L, lastSkipAt = 0L, noAutoFavorite = false)
                )
            }
        } else {
            dao.removeFavorite(uri)
            // Un-hearting means "not this one": never add it automatically again
            val habit = dao.habit(uri) ?: SongHabit(uri)
            dao.putHabit(habit.copy(noAutoFavorite = true))
        }
    }

    fun lyricsFor(uri: String): Flow<LyricsEntry?> = dao.lyricsFlow(uri)

    suspend fun saveLyrics(uri: String, text: String) =
        dao.putLyrics(LyricsEntry(uri, text, System.currentTimeMillis()))

    suspend fun removeLyrics(uri: String) = dao.deleteLyrics(uri)

    // ----- Playlists -----

    val playlists: Flow<List<PlaylistSummary>> = dao.playlistsWithCount()

    fun playlistItems(id: Long): Flow<List<PlaylistItem>> = dao.playlistItems(id)

    fun playlistIdsFor(uri: String): Flow<List<Long>> = dao.playlistIdsFor(uri)

    /** The songs of a playlist, in the order the user arranged them. */
    suspend fun playlistUris(id: Long): List<String> = dao.playlistItemsOnce(id).map { it.uri }

    suspend fun createPlaylist(name: String): Long {
        val now = System.currentTimeMillis()
        return dao.insertPlaylist(
            Playlist(name = PlaylistOrder.cleanName(name), createdAt = now, updatedAt = now)
        )
    }

    suspend fun renamePlaylist(id: Long, name: String) {
        val clean = PlaylistOrder.cleanName(name)
        if (clean.isNotEmpty()) dao.renamePlaylist(id, clean, System.currentTimeMillis())
    }

    suspend fun deletePlaylist(id: Long) {
        dao.deletePlaylistItems(id)
        dao.deletePlaylist(id)
    }

    suspend fun addToPlaylist(id: Long, uris: List<String>) {
        val existing = dao.playlistItemsOnce(id).mapTo(HashSet()) { it.uri }
        val now = System.currentTimeMillis()
        var position = dao.maxPosition(id) + 1
        for (uri in uris.distinct()) {
            if (uri in existing) continue
            dao.addPlaylistItem(PlaylistItem(id, uri, position++, now))
            // A song you curate isn't a song to clean up
            dao.habit(uri)?.takeIf { it.firstSkipAt > 0L }?.let {
                dao.putHabit(it.copy(skips = 0, firstSkipAt = 0L, lastSkipAt = 0L))
            }
        }
        dao.touchPlaylist(id, now)
    }

    suspend fun removeFromPlaylist(id: Long, uri: String) {
        dao.removePlaylistItem(id, uri)
        dao.touchPlaylist(id, System.currentTimeMillis())
    }

    suspend fun moveInPlaylist(id: Long, uri: String, delta: Int) {
        val items = dao.playlistItemsOnce(id)
        val from = items.indexOfFirst { it.uri == uri }
        if (from < 0) return
        val moved = PlaylistOrder.move(items, from, delta)
        if (moved == items) return
        dao.putPlaylistItems(moved.mapIndexed { i, item -> item.copy(position = i) })
        dao.touchPlaylist(id, System.currentTimeMillis())
    }

    // ----- Scanning -----

    /** Adds new files, updates changed ones, removes files that no longer exist. */
    suspend fun rescan() {
        val found = scanner.scan()

        // The user's own choices win over the automatic guess
        val kinds = dao.allOverrides().associate { it.uri to it.kind }
        val names = dao.allNameOverrides().associateBy { it.uri }
        val applied = found.map { item ->
            var result = item
            val kind = kinds[item.uri]
            if (kind != null && item.isVideo) result = result.copy(kind = kind)
            val name = names[item.uri]
            if (name != null) result = renamed(result, name)
            result
        }
        dao.upsertAll(applied)

        val foundUris = found.map { it.uri }.toHashSet()
        dao.allUris()
            .filter { it !in foundUris }
            .chunked(500)
            .forEach { dao.deleteByUris(it) }

        // Forget choices about files that no longer exist
        kinds.keys
            .filter { it !in foundUris }
            .chunked(500)
            .forEach { dao.deleteOverrides(it) }

        names.keys
            .filter { it !in foundUris }
            .chunked(500)
            .forEach { dao.deleteNameOverrides(it) }

        dao.favoriteUrisOnce()
            .filter { it !in foundUris }
            .chunked(500)
            .forEach { dao.deleteFavorites(it) }

        dao.lyricsUris()
            .filter { it !in foundUris }
            .chunked(500)
            .forEach { dao.deleteLyricsFor(it) }

        // Clean-up notes for vanished files, and play history older than six months
        dao.allHabits()
            .map { it.uri }
            .filter { it !in foundUris }
            .chunked(500)
            .forEach { dao.deleteHabits(it) }
        dao.pruneEvents(System.currentTimeMillis() - Habits.HISTORY_DAYS * Habits.DAY_MS)

        // Playlists: drop songs whose files no longer exist
        dao.playlistMemberUris()
            .filter { it !in foundUris }
            .chunked(500)
            .forEach { dao.deletePlaylistItemsFor(it) }
    }
}