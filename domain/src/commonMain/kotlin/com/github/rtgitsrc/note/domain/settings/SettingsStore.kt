package com.github.rtgitsrc.note.domain.settings

import com.github.rtgitsrc.note.domain.list.DateFilter
import com.github.rtgitsrc.note.domain.list.SortOrder
import kotlinx.coroutines.flow.Flow

interface SettingsStore {
    val themeColour: Flow<ThemeColour>

    /** Opaque folder handle, null until the user picked a folder. */
    val notesFolder: Flow<String?>
    val listPreferences: Flow<ListPreferences>
    suspend fun setThemeColour(colour: ThemeColour)
    suspend fun setNotesFolder(handle: String?)
    suspend fun setSortOrder(order: SortOrder)
    suspend fun setDateFilter(filter: DateFilter)
}

data class ListPreferences(
    val sort: SortOrder = SortOrder(),
    val dateFilter: DateFilter = DateFilter.ALL,
)
