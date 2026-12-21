package com.github.rtgitsrc.note.ui.setup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.rtgitsrc.note.domain.settings.SettingsStore
import kotlinx.coroutines.launch

class FolderSetupViewModel(private val settings: SettingsStore) : ViewModel() {
    fun onFolderPicked(handle: String?) {
        if (handle != null) {
            viewModelScope.launch { settings.setNotesFolder(handle) }
        }
    }
}
