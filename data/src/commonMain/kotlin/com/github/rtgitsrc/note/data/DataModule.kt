package com.github.rtgitsrc.note.data

import com.github.rtgitsrc.note.domain.settings.SettingsStore
import org.koin.core.module.Module
import org.koin.dsl.module

val dataModule: Module = module {
    single<SettingsStore> { PreferencesSettingsStore(get()) }
}
