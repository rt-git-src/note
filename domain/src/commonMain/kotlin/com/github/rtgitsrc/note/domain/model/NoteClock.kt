package com.github.rtgitsrc.note.domain.model

interface NoteClock {
    fun nowMillis(): Long

    /** Epoch millis of 00:00 today in the device time zone. */
    fun startOfTodayMillis(): Long
}
