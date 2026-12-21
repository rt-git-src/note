package com.github.rtgitsrc.note.ui.root

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.rtgitsrc.note.domain.repository.FolderStatus
import com.github.rtgitsrc.note.domain.repository.NoteRepository
import com.github.rtgitsrc.note.domain.settings.SettingsStore
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

sealed interface RootState {
    data object Loading : RootState
    data class NeedsFolder(val accessLost: Boolean) : RootState
    data object Ready : RootState
}

class RootViewModel(settings: SettingsStore, repository: NoteRepository) : ViewModel() {
    val state: StateFlow<RootState> = combine(
        settings.notesFolder,
        repository.snapshot.map { it.status }.distinctUntilChanged(),
    ) { folder, status ->
        when {
            folder == null -> RootState.NeedsFolder(accessLost = false)
            status == FolderStatus.ACCESS_LOST -> RootState.NeedsFolder(accessLost = true)
            else -> RootState.Ready
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RootState.Loading)
}
