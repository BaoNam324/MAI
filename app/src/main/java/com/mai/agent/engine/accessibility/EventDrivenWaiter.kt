package com.mai.agent.engine.accessibility

import com.mai.agent.ai.schema.WaitMode
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

enum class UiEventKind {
    WINDOW_STATE_CHANGED,
    WINDOW_CONTENT_CHANGED,
}

/**
 * Replaces blind fixed delays with Accessibility event-driven settling:
 * waits for window/content events + a short quiet debounce (~250ms) bounded by timeoutMs.
 */
class EventDrivenWaiter(
    private val defaultDebounceMs: Long = 250L,
) {
    private val events = MutableSharedFlow<UiEventKind>(
        extraBufferCapacity = 32,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    fun notifyEvent(kind: UiEventKind) {
        events.tryEmit(kind)
    }

    suspend fun awaitSettled(
        waitMode: WaitMode,
        timeoutMs: Long,
        debounceMs: Long = defaultDebounceMs,
    ): Boolean {
        if (waitMode == WaitMode.NONE || timeoutMs <= 0L) return true

        val firstMatched = withTimeoutOrNull(timeoutMs) {
            events.first { kind ->
                when (waitMode) {
                    WaitMode.WINDOW_CHANGE -> kind == UiEventKind.WINDOW_STATE_CHANGED
                    WaitMode.AUTO -> true
                    WaitMode.NONE -> true
                }
            }
        } ?: return false

        // Debounce until UI settles (no further events for debounceMs) or remaining budget expires
        val settleBudgetMs = (timeoutMs / 2L).coerceAtLeast(debounceMs)
        withTimeoutOrNull(settleBudgetMs) {
            while (true) {
                val next = withTimeoutOrNull(debounceMs) {
                    events.first()
                }
                if (next == null) break
            }
        }
        return firstMatched != null
    }
}
