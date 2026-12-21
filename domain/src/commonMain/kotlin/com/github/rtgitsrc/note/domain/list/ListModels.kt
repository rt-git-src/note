package com.github.rtgitsrc.note.domain.list

import com.github.rtgitsrc.note.domain.model.Note
import com.github.rtgitsrc.note.domain.search.SearchMatch

enum class SortField { MODIFIED, NAME, SIZE }
enum class SortDirection { ASCENDING, DESCENDING }
enum class DateFilter { ALL, TODAY, LAST_7_DAYS, LAST_30_DAYS }

data class SortOrder(
    val field: SortField = SortField.MODIFIED,
    val direction: SortDirection = SortDirection.DESCENDING,
)

data class ListQuery(
    val search: String = "",
    val sort: SortOrder = SortOrder(),
    val dateFilter: DateFilter = DateFilter.ALL,
)

/** One visible row. [match] is null when no search is active. */
data class NoteRow(val note: Note, val match: SearchMatch?)
