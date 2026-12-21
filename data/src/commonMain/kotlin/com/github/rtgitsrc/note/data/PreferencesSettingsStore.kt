package com.github.rtgitsrc.note.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.github.rtgitsrc.note.domain.list.DateFilter
import com.github.rtgitsrc.note.domain.list.SortDirection
import com.github.rtgitsrc.note.domain.list.SortField
import com.github.rtgitsrc.note.domain.list.SortOrder
import com.github.rtgitsrc.note.domain.settings.ListPreferences
import com.github.rtgitsrc.note.domain.settings.SettingsStore
import com.github.rtgitsrc.note.domain.settings.ThemeColour
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class PreferencesSettingsStore(private val store: DataStore<Preferences>) : SettingsStore {
    private object Keys {
        val theme = stringPreferencesKey("theme_colour")
        val folder = stringPreferencesKey("notes_folder")
        val sortField = stringPreferencesKey("sort_field")
        val sortDirection = stringPreferencesKey("sort_direction")
        val dateFilter = stringPreferencesKey("date_filter")
    }

    override val themeColour: Flow<ThemeColour> =
        store.data.map { ThemeColour.fromStorageId(it[Keys.theme]) ?: ThemeColour.LAVENDER }

    override val notesFolder: Flow<String?> = store.data.map { it[Keys.folder] }

    override val listPreferences: Flow<ListPreferences> = store.data.map { p ->
        ListPreferences(
            sort = SortOrder(
                field = enumOrDefault(p[Keys.sortField], SortField.MODIFIED),
                direction = enumOrDefault(p[Keys.sortDirection], SortDirection.DESCENDING),
            ),
            dateFilter = enumOrDefault(p[Keys.dateFilter], DateFilter.ALL),
        )
    }

    override suspend fun setThemeColour(colour: ThemeColour) {
        store.edit { it[Keys.theme] = colour.storageId }
    }

    override suspend fun setNotesFolder(handle: String?) {
        store.edit { if (handle == null) it.remove(Keys.folder) else it[Keys.folder] = handle }
    }

    override suspend fun setSortOrder(order: SortOrder) {
        store.edit {
            it[Keys.sortField] = order.field.name
            it[Keys.sortDirection] = order.direction.name
        }
    }

    override suspend fun setDateFilter(filter: DateFilter) {
        store.edit { it[Keys.dateFilter] = filter.name }
    }
}

private inline fun <reified E : Enum<E>> enumOrDefault(stored: String?, default: E): E =
    enumValues<E>().firstOrNull { it.name == stored } ?: default
