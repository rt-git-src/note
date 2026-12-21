package com.github.rtgitsrc.note.ui

import com.github.rtgitsrc.note.domain.settings.ThemeColour
import com.github.rtgitsrc.note.ui.platform.AppInfo
import com.github.rtgitsrc.note.ui.settings.SettingsViewModel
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
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {
    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private val appInfo = object : AppInfo {
        override val version: String = "9.9.9"
    }

    private fun TestScope.newVm(settings: FakeSettingsStore): SettingsViewModel {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val vm = SettingsViewModel(settings, appInfo)
        backgroundScope.launch { vm.state.collect {} }
        return vm
    }

    @Test
    fun initialState() = runTest {
        val settings = FakeSettingsStore(
            initialFolder = "content://com.android.externalstorage.documents/tree/primary%3ANotes%2FWork",
        ).apply { themeFlow.value = ThemeColour.ROSE }
        val vm = newVm(settings)
        advanceUntilIdle()
        assertEquals(ThemeColour.ROSE, vm.state.value.themeColour)
        assertEquals("Notes/Work", vm.state.value.folderName)
        assertEquals("9.9.9", vm.state.value.version)
    }

    @Test
    fun noFolderGivesNullName() = runTest {
        val vm = newVm(FakeSettingsStore(initialFolder = null))
        advanceUntilIdle()
        assertNull(vm.state.value.folderName)
    }

    @Test
    fun themeSelectionPersists() = runTest {
        val settings = FakeSettingsStore()
        val vm = newVm(settings)
        advanceUntilIdle()
        vm.onThemeSelected(ThemeColour.MINT)
        advanceUntilIdle()
        assertEquals(listOf(ThemeColour.MINT), settings.themeCalls)
        assertEquals(ThemeColour.MINT, vm.state.value.themeColour)
    }

    @Test
    fun folderPickPersistsAndNullIgnored() = runTest {
        val settings = FakeSettingsStore(initialFolder = null)
        val vm = newVm(settings)
        advanceUntilIdle()
        vm.onFolderPicked("tree://x")
        advanceUntilIdle()
        assertEquals(listOf<String?>("tree://x"), settings.folderCalls)
        assertEquals("tree://x", settings.folderFlow.value)

        vm.onFolderPicked(null)
        advanceUntilIdle()
        assertEquals(listOf<String?>("tree://x"), settings.folderCalls)
        assertEquals("tree://x", settings.folderFlow.value)
    }
}
