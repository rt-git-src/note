package com.github.rtgitsrc.note.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.rtgitsrc.note.domain.settings.SettingsStore
import com.github.rtgitsrc.note.domain.settings.ThemeColour
import com.github.rtgitsrc.note.ui.format.folderDisplayName
import com.github.rtgitsrc.note.ui.platform.AppInfo
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SettingsUiState(
    val themeColour: ThemeColour = ThemeColour.LAVENDER,
    /** `folderDisplayName(handle)` or null. */
    val folderName: String? = null,
    val version: String = "",
)

class SettingsViewModel(
    private val settings: SettingsStore,
    appInfo: AppInfo,
) : ViewModel() {
    val state: StateFlow<SettingsUiState> = combine(
        settings.themeColour,
        settings.notesFolder,
    ) { theme, folder ->
        SettingsUiState(
            themeColour = theme,
            folderName = folder?.let(::folderDisplayName),
            version = appInfo.version,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUiState(version = appInfo.version))

    fun onThemeSelected(colour: ThemeColour) {
        viewModelScope.launch { settings.setThemeColour(colour) }
    }

    fun onFolderPicked(handle: String?) {
        if (handle != null) {
            viewModelScope.launch { settings.setNotesFolder(handle) }
        }
    }
}
