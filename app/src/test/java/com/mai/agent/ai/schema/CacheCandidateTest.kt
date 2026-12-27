package com.mai.agent.ai.schema

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CacheCandidateTest {

    private val open = IntentAction(action = "open_app", target = "youtube")
    private val ok = BatchOutcome(completedSteps = 1)

    private fun plan(action: AgentAction) = ActionEnvelope(actions = listOf(action))

    @Test
    fun `single batch run is cached as done even when AI verifies on a second turn`() {
        val candidate = CacheCandidate<String>()
        candidate.onBatch("home", plan(open), ok, visionActive = false)
        candidate.onBatch("youtube", plan(DoneAction("xong")), ok, visionActive = false)
        assertEquals("home", candidate.result()?.first)
        assertEquals(EnvelopeStatus.DONE, candidate.result()?.second?.status)
    }

    @Test
    fun `multi step runs are never cached`() {
        val candidate = CacheCandidate<String>()
        candidate.onBatch("home", plan(open), ok, visionActive = false)
        candidate.onBatch("youtube", plan(ClickNodeAction(2)), ok, visionActive = false)
        assertNull(candidate.result())
    }

    @Test
    fun `failed or discarded runs are never cached`() {
        val failed = CacheCandidate<String>()
        failed.onBatch("home", plan(open), BatchOutcome(failureMessage = "lỗi"), visionActive = false)
        assertNull(failed.result())

        val discarded = CacheCandidate<String>()
        discarded.discard()
        discarded.onBatch("home", plan(open), ok, visionActive = false)
        assertNull(discarded.result())
    }
}
