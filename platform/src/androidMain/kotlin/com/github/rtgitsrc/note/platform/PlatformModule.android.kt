package com.github.rtgitsrc.note.platform

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import com.github.rtgitsrc.note.domain.folder.NoteFolderFactory
import com.github.rtgitsrc.note.platform.android.SafNoteFolderFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.Module
import org.koin.dsl.module

actual fun platformModule(): Module = module {
    single<NoteFolderFactory> { SafNoteFolderFactory(androidContext()) }
    single<DataStore<Preferences>> {
        val context = androidContext()
        PreferenceDataStoreFactory.create(
            scope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
        ) { context.filesDir.resolve("datastore/note_settings.preferences_pb") }
    }
}
