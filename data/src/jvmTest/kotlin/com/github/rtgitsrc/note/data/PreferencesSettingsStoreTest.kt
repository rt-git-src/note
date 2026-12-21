package com.github.rtgitsrc.note.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.github.rtgitsrc.note.domain.list.DateFilter
import com.github.rtgitsrc.note.domain.list.SortDirection
import com.github.rtgitsrc.note.domain.list.SortField
import com.github.rtgitsrc.note.domain.list.SortOrder
import com.github.rtgitsrc.note.domain.settings.ListPreferences
import com.github.rtgitsrc.note.domain.settings.ThemeColour
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PreferencesSettingsStoreTest {
    private fun TestScope.newStore(): Pair<PreferencesSettingsStore, DataStore<Preferences>> {
        val file = kotlin.io.path.createTempDirectory("note-prefs").resolve("settings.preferences_pb").toFile()
        val ds = PreferenceDataStoreFactory.create(scope = backgroundScope) { file }
        return PreferencesSettingsStore(ds) to ds
    }

    @Test
    fun defaultsOnEmptyStore() = runTest {
        val (store, _) = newStore()
        assertEquals(ThemeColour.LAVENDER, store.themeColour.first())
        assertNull(store.notesFolder.first())
        assertEquals(ListPreferences(SortOrder(SortField.MODIFIED, SortDirection.DESCENDING), DateFilter.ALL), store.listPreferences.first())
    }

    @Test
    fun settersRoundTrip() = runTest {
        val (store, _) = newStore()
        ThemeColour.entries.forEach { colour ->
            store.setThemeColour(colour)
            assertEquals(colour, store.themeColour.first())
        }
        store.setNotesFolder("content://tree/abc")
        assertEquals("content://tree/abc", store.notesFolder.first())
        store.setNotesFolder(null)
        assertNull(store.notesFolder.first())
        store.setSortOrder(SortOrder(SortField.NAME, SortDirection.ASCENDING))
        assertEquals(SortOrder(SortField.NAME, SortDirection.ASCENDING), store.listPreferences.first().sort)
        store.setDateFilter(DateFilter.LAST_7_DAYS)
        assertEquals(DateFilter.LAST_7_DAYS, store.listPreferences.first().dateFilter)
    }

    @Test
    fun sortAndFilterAreIndependent() = runTest {
        val (store, _) = newStore()
        store.setSortOrder(SortOrder(SortField.SIZE, SortDirection.ASCENDING))
        assertEquals(DateFilter.ALL, store.listPreferences.first().dateFilter)
        store.setDateFilter(DateFilter.TODAY)
        assertEquals(SortOrder(SortField.SIZE, SortDirection.ASCENDING), store.listPreferences.first().sort)
    }

    @Test
    fun unknownStoredStringsFallBackToDefaults() = runTest {
        val (store, ds) = newStore()
        ds.edit {
            it[stringPreferencesKey("theme_colour")] = "nope"
            it[stringPreferencesKey("sort_field")] = "BOGUS"
            it[stringPreferencesKey("sort_direction")] = "BOGUS"
            it[stringPreferencesKey("date_filter")] = "BOGUS"
        }
        assertEquals(ThemeColour.LAVENDER, store.themeColour.first())
        assertEquals(ListPreferences(SortOrder(SortField.MODIFIED, SortDirection.DESCENDING), DateFilter.ALL), store.listPreferences.first())
    }
}
