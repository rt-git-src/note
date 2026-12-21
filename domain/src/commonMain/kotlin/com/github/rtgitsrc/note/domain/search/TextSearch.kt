package com.github.rtgitsrc.note.domain.search

object TextSearch {
    /**
     * All non-overlapping, case-insensitive occurrences of [query] in [text], left to right.
     * Ranges are inclusive (`first..last`). Empty query → empty list. The query is used as is (not trimmed).
     */
    fun findAll(text: String, query: String): List<IntRange> {
        if (query.isEmpty()) return emptyList()
        val result = ArrayList<IntRange>()
        var from = 0
        while (from <= text.length - query.length) {
            val i = text.indexOf(query, from, ignoreCase = true)
            if (i < 0) break
            result += i..(i + query.length - 1)
            from = i + query.length
        }
        return result
    }

    /** Index of the next match with wrap-around. [current] = -1 means "none selected yet". Count 0 → -1. */
    fun next(current: Int, count: Int): Int = if (count == 0) -1 else (current + 1) % count

    /** Index of the previous match with wrap-around. Count 0 → -1. */
    fun previous(current: Int, count: Int): Int = when {
        count == 0 -> -1
        current <= 0 -> count - 1
        else -> current - 1
    }

    /** Index of the first match whose start is ≥ [offset]; 0 if none; -1 if [matches] is empty. */
    fun indexAtOrAfter(matches: List<IntRange>, offset: Int): Int {
        if (matches.isEmpty()) return -1
        val i = matches.indexOfFirst { it.first >= offset }
        return if (i >= 0) i else 0
    }
}
