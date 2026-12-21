package com.github.rtgitsrc.note.app

import com.github.rtgitsrc.note.data.dataModule
import com.github.rtgitsrc.note.domain.events.RefreshBus
import com.github.rtgitsrc.note.domain.model.NoteClock
import com.github.rtgitsrc.note.domain.repository.FolderNoteRepository
import com.github.rtgitsrc.note.domain.repository.NoteRepository
import com.github.rtgitsrc.note.platform.platformModule
import com.github.rtgitsrc.note.ui.di.uiModule
import com.github.rtgitsrc.note.ui.platform.AppInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toLocalDateTime
import org.koin.core.module.Module
import org.koin.dsl.module
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

@OptIn(ExperimentalTime::class)
private object SystemNoteClock : NoteClock {
    override fun nowMillis(): Long = Clock.System.now().toEpochMilliseconds()
    override fun startOfTodayMillis(): Long {
        val zone = TimeZone.currentSystemDefault()
        return Clock.System.now().toLocalDateTime(zone).date.atStartOfDayIn(zone).toEpochMilliseconds()
    }
}

val appModule: Module = module {
    single<NoteClock> { SystemNoteClock }
    single<AppInfo> { object : AppInfo { override val version = "0.1.0" } }
    single { RefreshBus() }
    single<NoteRepository> {
        FolderNoteRepository(
            settings = get(),
            factory = get(),
            refreshBus = get(),
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
        )
    }
}

fun appModules(): List<Module> = listOf(dataModule, platformModule(), uiModule, appModule)
