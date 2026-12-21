package com.github.rtgitsrc.note.ui

import com.github.rtgitsrc.note.domain.repository.FolderStatus
import com.github.rtgitsrc.note.domain.repository.NoteSnapshot
import com.github.rtgitsrc.note.ui.root.RootState
import com.github.rtgitsrc.note.ui.root.RootViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class RootViewModelTest {
    @BeforeTest
    fun setUp() = Dispatchers.setMain(StandardTestDispatcher())

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.start(settings: FakeSettingsStore, repo: FakeNoteRepository): Pair<RootViewModel, List<RootState>> {
        val vm = RootViewModel(settings, repo)
        val seen = mutableListOf<RootState>()
        backgroundScope.launch { vm.state.collect { seen += it } }
        return vm to seen
    }

    @Test
    fun loadingBeforeFirstEmission() = runTest {
        val vm = RootViewModel(FakeSettingsStore(), FakeNoteRepository())
        assertEquals(RootState.Loading, vm.state.value)
    }

    @Test
    fun noFolderNeedsFolder() = runTest {
        val settings = FakeSettingsStore(initialFolder = null)
        val repo = FakeNoteRepository()
        val (vm, _) = start(settings, repo)
        advanceUntilIdle()
        assertEquals(RootState.NeedsFolder(accessLost = false), vm.state.value)
    }

    @Test
    fun folderReady() = runTest {
        val settings = FakeSettingsStore()
        val repo = FakeNoteRepository().apply { snapshotFlow.value = NoteSnapshot(status = FolderStatus.READY) }
        val (vm, _) = start(settings, repo)
        advanceUntilIdle()
        assertEquals(RootState.Ready, vm.state.value)
    }

    @Test
    fun accessLostNeedsFolderWithWarning() = runTest {
        val settings = FakeSettingsStore()
        val repo = FakeNoteRepository().apply { snapshotFlow.value = NoteSnapshot(status = FolderStatus.ACCESS_LOST) }
        val (vm, _) = start(settings, repo)
        advanceUntilIdle()
        assertEquals(RootState.NeedsFolder(accessLost = true), vm.state.value)
    }
}
