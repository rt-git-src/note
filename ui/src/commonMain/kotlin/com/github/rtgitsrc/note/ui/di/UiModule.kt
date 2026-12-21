package com.github.rtgitsrc.note.ui.di

import com.github.rtgitsrc.note.ui.editor.EditorViewModel
import com.github.rtgitsrc.note.ui.list.ListViewModel
import com.github.rtgitsrc.note.ui.root.RootViewModel
import com.github.rtgitsrc.note.ui.settings.SettingsViewModel
import com.github.rtgitsrc.note.ui.setup.FolderSetupViewModel
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val uiModule: Module = module {
    viewModel { RootViewModel(settings = get(), repository = get()) }
    viewModel { FolderSetupViewModel(settings = get()) }
    viewModel { ListViewModel(repository = get(), settings = get(), clock = get()) }
    viewModel { (id: String) -> EditorViewModel(noteId = id, repository = get()) }
    viewModel { SettingsViewModel(settings = get(), appInfo = get()) }
}
