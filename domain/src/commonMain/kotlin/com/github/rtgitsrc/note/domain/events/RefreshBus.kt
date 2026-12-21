package com.github.rtgitsrc.note.domain.events

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow

/** App-level nudge ("rescan now"), e.g. from MainActivity.onResume or after a local mutation. */
class RefreshBus {
    private val _events = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val events: SharedFlow<Unit> = _events
    fun ping() {
        _events.tryEmit(Unit)
    }
}
