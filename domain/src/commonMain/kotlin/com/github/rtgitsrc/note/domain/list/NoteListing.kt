package com.github.rtgitsrc.note.domain.list

import com.github.rtgitsrc.note.domain.model.Note
import com.github.rtgitsrc.note.domain.model.NoteClock
import com.github.rtgitsrc.note.domain.search.NoteSearch

object NoteListing {
    private const val DAY_MILLIS = 24L * 60 * 60 * 1000

    /** Pipeline D8: filter → search → sort. */
    fun build(notes: List<Note>, query: ListQuery, clock: NoteClock): List<NoteRow> {
        val cutoff: Long? = when (query.dateFilter) {
            DateFilter.ALL -> null
            DateFilter.TODAY -> clock.startOfTodayMillis()
            DateFilter.LAST_7_DAYS -> clock.nowMillis() - 7 * DAY_MILLIS
            DateFilter.LAST_30_DAYS -> clock.nowMillis() - 30 * DAY_MILLIS
        }
        val filtered = if (cutoff == null) notes else notes.filter { it.entry.lastModified >= cutoff }
        val search = query.search.trim()
        val rows = if (search.isEmpty()) {
            filtered.map { NoteRow(it, null) }
        } else {
            filtered.mapNotNull { note -> NoteSearch.match(note, search)?.let { NoteRow(note, it) } }
        }
        return rows.sortedWith(comparatorFor(query.sort))
    }

    private fun comparatorFor(order: SortOrder): Comparator<NoteRow> {
        val ascending = Comparator<NoteRow> { a, b ->
            val primary = when (order.field) {
                SortField.MODIFIED -> a.note.entry.lastModified.compareTo(b.note.entry.lastModified)
                SortField.SIZE -> a.note.entry.size.compareTo(b.note.entry.size)
                SortField.NAME -> naturalCompare(a.note.name, b.note.name)
            }
            if (primary != 0) {
                primary
            } else {
                val byName = naturalCompare(a.note.name, b.note.name)
                if (byName != 0) byName else a.note.name.compareTo(b.note.name)
            }
        }
        return if (order.direction == SortDirection.DESCENDING) ascending.reversed() else ascending
    }
}

/** Case-insensitive comparison where runs of digits compare by numeric value ("note 2" < "note 10"). */
fun naturalCompare(a: String, b: String): Int {
    var i = 0
    var j = 0
    while (i < a.length && j < b.length) {
        val ca = a[i]
        val cb = b[j]
        if (ca.isDigit() && cb.isDigit()) {
            val ei = digitRunEnd(a, i)
            val ej = digitRunEnd(b, j)
            val ra = a.substring(i, ei).trimStart('0')
            val rb = b.substring(j, ej).trimStart('0')
            if (ra.length != rb.length) return ra.length.compareTo(rb.length)
            val c = ra.compareTo(rb)
            if (c != 0) return c
            i = ei
            j = ej
        } else {
            val c = ca.lowercaseChar().compareTo(cb.lowercaseChar())
            if (c != 0) return c
            i++
            j++
        }
    }
    return (a.length - i).compareTo(b.length - j)
}

private fun digitRunEnd(s: String, start: Int): Int {
    var e = start
    while (e < s.length && s[e].isDigit()) e++
    return e
}
