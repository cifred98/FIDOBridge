package com.puntokek.fidobridge.debug

import com.puntokek.fidobridge.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.Instant

/** A bounded, process-local list. Never written to disk, Logcat or saved UI state. */
internal class StatusHistory(private val enabled: Boolean) {
    private val current = MutableStateFlow<List<LogEntry>>(emptyList())
    val entries = current.asStateFlow()
    private var nextId = 0L

    @Synchronized
    fun record(event: SessionEvent) {
        if (!enabled) return
        current.value = listOf(LogEntry(nextId++, Instant.now(), event)) + current.value.take(MAX_ENTRIES - 1)
    }

    @Synchronized
    fun clear() {
        current.value = emptyList()
    }

    companion object {
        const val MAX_ENTRIES = 100
    }
}

internal val DebugLog = StatusHistory(enabled = BuildConfig.DEBUG)
