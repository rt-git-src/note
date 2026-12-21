package com.github.rtgitsrc.note.ui.list

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.rtgitsrc.note.domain.folder.DeleteResult
import com.github.rtgitsrc.note.domain.list.DateFilter
import com.github.rtgitsrc.note.domain.list.ListQuery
import com.github.rtgitsrc.note.domain.list.NoteListing
import com.github.rtgitsrc.note.domain.list.NoteRow
import com.github.rtgitsrc.note.domain.list.SortDirection
import com.github.rtgitsrc.note.domain.list.SortField
import com.github.rtgitsrc.note.domain.list.SortOrder
import com.github.rtgitsrc.note.domain.model.Note
import com.github.rtgitsrc.note.domain.model.NoteClock
import com.github.rtgitsrc.note.domain.repository.FolderStatus
import com.github.rtgitsrc.note.domain.repository.IndexProgress
import com.github.rtgitsrc.note.domain.repository.NoteRepository
import com.github.rtgitsrc.note.domain.settings.SettingsStore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

data class ListUiState(
    val status: FolderStatus = FolderStatus.LOADING,
    val rows: List<NoteRow> = emptyList(),
    /** What the user typed (immediate). */
    val search: String = "",
    val sort: SortOrder = SortOrder(),
    val dateFilter: DateFilter = DateFilter.ALL,
    /** Notes in the folder before filter and search. */
    val totalCount: Int = 0,
    val indexing: IndexProgress? = null,
    val startOfTodayMillis: Long = 0,
    val deleteFailed: Boolean = false,
    val folderError: Boolean = false,
) {
    val filtersActive: Boolean get() = sort != SortOrder() || dateFilter != DateFilter.ALL
    val isEmptyFolder: Boolean get() = status == FolderStatus.READY && totalCount == 0
    val noMatches: Boolean get() = totalCount > 0 && rows.isEmpty()
}

@OptIn(FlowPreview::class)
class ListViewModel(
    private val repository: NoteRepository,
    private val settings: SettingsStore,
    private val clock: NoteClock,
    worker: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {
    private val typed = MutableStateFlow("")
    private val debouncedTyped = typed.debounce(200.milliseconds).onStart { emit("") }.distinctUntilChanged()
    private val deleteFailed = MutableStateFlow(false)

    val state: StateFlow<ListUiState> = combine(
        repository.snapshot,
        settings.listPreferences,
        typed,
        debouncedTyped,
    ) { snapshot, prefs, search, debounced ->
        ListUiState(
            status = snapshot.status,
            rows = NoteListing.build(
                snapshot.notes,
                ListQuery(search = debounced, sort = prefs.sort, dateFilter = prefs.dateFilter),
                clock,
            ),
            search = search,
            sort = prefs.sort,
            dateFilter = prefs.dateFilter,
            totalCount = snapshot.notes.size,
            indexing = snapshot.indexing,
            startOfTodayMillis = clock.startOfTodayMillis(),
            folderError = snapshot.status == FolderStatus.ERROR,
        )
    }
        .flowOn(worker)
        .combine(deleteFailed) { current, failed -> current.copy(deleteFailed = failed) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ListUiState())

    fun onSearchChange(text: String) {
        typed.value = text
    }

    fun onSortFieldChange(field: SortField) {
        viewModelScope.launch {
            val current = settings.listPreferences.first().sort
            settings.setSortOrder(current.copy(field = field))
        }
    }

    fun onSortDirectionChange(direction: SortDirection) {
        viewModelScope.launch {
            val current = settings.listPreferences.first().sort
            settings.setSortOrder(current.copy(direction = direction))
        }
    }

    fun onDateFilterChange(filter: DateFilter) {
        viewModelScope.launch { settings.setDateFilter(filter) }
    }

    fun onResetFilters() {
        viewModelScope.launch {
            settings.setSortOrder(SortOrder())
            settings.setDateFilter(DateFilter.ALL)
        }
    }

    fun delete(note: Note) {
        viewModelScope.launch {
            when (repository.delete(note.id)) {
                DeleteResult.Deleted, DeleteResult.Missing -> Unit
                is DeleteResult.Failed -> deleteFailed.value = true
            }
        }
    }

    fun dismissError() {
        deleteFailed.value = false
    }
}
