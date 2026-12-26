package com.example.spool.domain

object PlaylistOrder {
    /** Moves the item at [index] by [delta] places, staying inside the list. */
    fun <T> move(items: List<T>, index: Int, delta: Int): List<T> {
        if (index !in items.indices) return items
        val to = (index + delta).coerceIn(0, items.lastIndex)
        if (to == index) return items
        val out = items.toMutableList()
        val moved = out.removeAt(index)
        out.add(to, moved)
        return out
    }

    /** A tidy playlist name: trimmed, single spaces, at most 60 characters. */
    fun cleanName(raw: String): String =
        raw.trim().replace(Regex("\\s+"), " ").take(60).trim()
}