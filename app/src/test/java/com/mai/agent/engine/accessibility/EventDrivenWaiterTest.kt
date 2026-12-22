package com.mai.agent.engine.accessibility

import com.mai.agent.ai.schema.WaitMode
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EventDrivenWaiterTest {

    @Test
    fun `returns immediately for WaitMode NONE`() = runTest {
        val waiter = EventDrivenWaiter(defaultDebounceMs = 50L)
        assertTrue(waiter.awaitSettled(WaitMode.NONE, timeoutMs = 1000L))
    }

    @Test
    fun `resolves when window change event arrives and settles`() = runTest {
        val waiter = EventDrivenWaiter(defaultDebounceMs = 50L)
        launch {
            delay(30L)
            waiter.notifyEvent(UiEventKind.WINDOW_STATE_CHANGED)
        }
        val settled = waiter.awaitSettled(WaitMode.WINDOW_CHANGE, timeoutMs = 1000L, debounceMs = 50L)
        assertTrue(settled)
    }

    @Test
    fun `returns false on timeout when no event fires`() = runTest {
        val waiter = EventDrivenWaiter(defaultDebounceMs = 50L)
        val settled = waiter.awaitSettled(WaitMode.WINDOW_CHANGE, timeoutMs = 100L, debounceMs = 20L)
        assertFalse(settled)
    }
}
