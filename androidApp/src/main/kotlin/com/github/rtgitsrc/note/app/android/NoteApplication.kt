package com.github.rtgitsrc.note.app.android

import android.app.Application
import com.github.rtgitsrc.note.app.appModules
import org.koin.android.ext.koin.androidContext
import org.koin.android.ext.koin.androidLogger
import org.koin.core.context.startKoin
import org.koin.core.logger.Level

class NoteApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        startKoin {
            androidLogger(Level.ERROR)
            androidContext(this@NoteApplication)
            modules(appModules())
        }
    }
}
