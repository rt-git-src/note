package com.github.rtgitsrc.note.ui

import com.github.rtgitsrc.note.domain.folder.DeleteResult
import com.github.rtgitsrc.note.domain.list.DateFilter
import com.github.rtgitsrc.note.domain.list.SortDirection
import com.github.rtgitsrc.note.domain.list.SortField
import com.github.rtgitsrc.note.domain.list.SortOrder
import com.github.rtgitsrc.note.domain.model.NoteId
import com.github.rtgitsrc.note.domain.repository.FolderStatus
import com.github.rtgitsrc.note.domain.repository.IndexProgress
import com.github.rtgitsrc.note.domain.repository.NoteSnapshot
import com.github.rtgitsrc.note.ui.list.ListViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ListViewModelTest {
    private val hour = 60L * 60 * 1000
    private val day = 24 * hour
    private val now = 100 * day

    private fun TestScope.newVm(
        repo: FakeNoteRepository = FakeNoteRepository(),
        settings: FakeSettingsStore = FakeSettingsStore(),
        clock: FakeNoteClock = FakeNoteClock(now = now, startOfToday = now - 3 * hour),
    ): ListViewModel {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val vm = ListViewModel(repo, settings, clock, worker = UnconfinedTestDispatcher(testScheduler))
        backgroundScope.launch { vm.state.collect {} }
        return vm
    }

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun rowsMirrorSnapshotDefaultModifiedDescending() = runTest {
        val repo = FakeNoteRepository()
        repo.snapshotFlow.value = NoteSnapshot(
            status = FolderStatus.READY,
            notes = listOf(note("old", "a", modified = 1), note("new", "b", modified = 3), note("mid", "c", modified = 2)),
        )
        val vm = newVm(repo)
        runCurrent()
        assertEquals(listOf("new", "mid", "old"), vm.state.value.rows.map { it.note.name })
    }

    @Test
    fun searchImmediateThenDebounced() = runTest {
        val repo = FakeNoteRepository()
        repo.snapshotFlow.value = NoteSnapshot(
            status = FolderStatus.READY,
            notes = listOf(
                note("Milk list", "buy", modified = 3),
                note("other", "buy MILK today", modified = 2),
                note("unrelated", "nothing", modified = 1),
            ),
        )
        val vm = newVm(repo)
        runCurrent()
        assertEquals(3, vm.state.value.rows.size)

        vm.onSearchChange("mi")
        runCurrent()
        assertEquals("mi", vm.state.value.search)
        assertEquals(3, vm.state.value.rows.size, "rows must not filter before debounce")

        advanceTimeBy(199)
        runCurrent()
        assertEquals(3, vm.state.value.rows.size)

        advanceTimeBy(1)
        runCurrent()
        assertEquals(setOf("Milk list", "other"), vm.state.value.rows.map { it.note.name }.toSet())
        assertTrue(vm.state.value.rows.all { it.match != null })
    }

    @Test
    fun nullBodyMatchesTitleOnly() = runTest {
        val repo = FakeNoteRepository()
        repo.snapshotFlow.value = NoteSnapshot(
            status = FolderStatus.READY,
            notes = listOf(note("Shopping", null, modified = 2), note("Other", null, modified = 1)),
        )
        val vm = newVm(repo)
        vm.onSearchChange("shop")
        advanceTimeBy(200)
        runCurrent()
        assertEquals(listOf("Shopping"), vm.state.value.rows.map { it.note.name })
    }

    @Test
    fun sortFilterPersistAndReset() = runTest {
        val repo = FakeNoteRepository()
        repo.snapshotFlow.value = NoteSnapshot(
            status = FolderStatus.READY,
            notes = listOf(
                note("b", "x", modified = now - hour),
                note("a", "x", modified = now - 5 * hour),
                note("c", "x", modified = now - 40 * day),
            ),
        )
        val settings = FakeSettingsStore()
        val vm = newVm(repo, settings)
        runCurrent()

        vm.onSortFieldChange(SortField.NAME)
        runCurrent()
        assertEquals(SortOrder(SortField.NAME, SortDirection.DESCENDING), settings.sortCalls.last())
        assertEquals(listOf("c", "b", "a"), vm.state.value.rows.map { it.note.name })
        assertTrue(vm.state.value.filtersActive)

        vm.onSortDirectionChange(SortDirection.ASCENDING)
        runCurrent()
        assertEquals(SortOrder(SortField.NAME, SortDirection.ASCENDING), settings.sortCalls.last())
        assertEquals(listOf("a", "b", "c"), vm.state.value.rows.map { it.note.name })

        vm.onDateFilterChange(DateFilter.TODAY)
        runCurrent()
        assertEquals(DateFilter.TODAY, settings.dateFilterCalls.last())
        assertEquals(listOf("b"), vm.state.value.rows.map { it.note.name })
        assertTrue(vm.state.value.filtersActive)

        vm.onSearchChange("x")
        advanceTimeBy(200)
        runCurrent()

        vm.onResetFilters()
        runCurrent()
        assertEquals(SortOrder(), settings.sortCalls.last())
        assertEquals(DateFilter.ALL, settings.dateFilterCalls.last())
        assertFalse(vm.state.value.filtersActive)
        assertEquals("x", vm.state.value.search, "search text must be untouched by reset")
    }

    @Test
    fun countsAndEmptyStates() = runTest {
        val repo = FakeNoteRepository()
        repo.snapshotFlow.value = NoteSnapshot(status = FolderStatus.READY, notes = emptyList())
        val vm = newVm(repo)
        runCurrent()
        assertTrue(vm.state.value.isEmptyFolder)
        assertFalse(vm.state.value.noMatches)
        assertEquals(0, vm.state.value.totalCount)

        repo.snapshotFlow.value = NoteSnapshot(status = FolderStatus.LOADING, notes = emptyList())
        runCurrent()
        assertFalse(vm.state.value.isEmptyFolder)

        repo.snapshotFlow.value = NoteSnapshot(status = FolderStatus.READY, notes = listOf(note("a", "x", modified = 1)))
        runCurrent()
        assertEquals(1, vm.state.value.totalCount)
        assertFalse(vm.state.value.isEmptyFolder)
        assertFalse(vm.state.value.noMatches)

        vm.onSearchChange("zzz")
        advanceTimeBy(200)
        runCurrent()
        assertEquals(1, vm.state.value.totalCount)
        assertTrue(vm.state.value.noMatches)
    }

    @Test
    fun deleteResults() = runTest {
        val repo = FakeNoteRepository()
        val vm = newVm(repo)
        runCurrent()
        val n = note("a")

        vm.delete(n)
        runCurrent()
        assertEquals(listOf(NoteId("a")), repo.deleted)
        assertFalse(vm.state.value.deleteFailed)

        repo.deleteResult = DeleteResult.Failed("x")
        vm.delete(n)
        runCurrent()
        assertTrue(vm.state.value.deleteFailed)
        vm.dismissError()
        runCurrent()
        assertFalse(vm.state.value.deleteFailed)

        repo.deleteResult = DeleteResult.Missing
        vm.delete(n)
        runCurrent()
        assertFalse(vm.state.value.deleteFailed)
    }

    @Test
    fun indexingStatusAndFolderErrorForwarded() = runTest {
        val repo = FakeNoteRepository()
        repo.snapshotFlow.value = NoteSnapshot(
            status = FolderStatus.READY,
            notes = listOf(note("a")),
            indexing = IndexProgress(1, 3),
        )
        val vm = newVm(repo)
        runCurrent()
        assertEquals(FolderStatus.READY, vm.state.value.status)
        assertEquals(IndexProgress(1, 3), vm.state.value.indexing)
        assertFalse(vm.state.value.folderError)

        repo.snapshotFlow.value = NoteSnapshot(status = FolderStatus.ERROR, errorMessage = "boom")
        runCurrent()
        assertEquals(FolderStatus.ERROR, vm.state.value.status)
        assertNull(vm.state.value.indexing)
        assertTrue(vm.state.value.folderError)
    }
}
