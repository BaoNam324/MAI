package com.mai.agent.ai.schema

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ActionCachePolicyTest {

    private fun intent(target: String = "youtube") = IntentAction(action = "open_app", target = target)

    private fun envelope(
        status: EnvelopeStatus = EnvelopeStatus.DONE,
        risk: RiskLevel = RiskLevel.LOW,
        actions: List<AgentAction> = listOf(intent()),
        speak: String? = "Đã xong",
    ) = ActionEnvelope(status = status, risk = risk, actions = actions, speak = speak)

    @Test
    fun `node actions touch ui nodes even when hidden in fallback`() {
        assertTrue(ClickNodeAction(nodeId = 3).touchesUiNodes())
        assertTrue(SetTextAction(nodeId = 3, text = "xin chào").touchesUiNodes())
        assertTrue(ScrollNodeAction(nodeId = 3).touchesUiNodes())

        val intentWithNodeFallback = intent().copy(fallback = ClickNodeAction(nodeId = 2))
        assertTrue(intentWithNodeFallback.touchesUiNodes())

        assertFalse(intent().touchesUiNodes())
        assertFalse(DoneAction(summary = "xong").touchesUiNodes())
        assertFalse(intent().copy(fallback = intent("khác")).touchesUiNodes())
    }

    @Test
    fun `envelope touches ui nodes when any action does`() {
        assertTrue(envelope(actions = listOf(intent(), ClickNodeAction(nodeId = 1))).touchesUiNodes())
        assertFalse(envelope(actions = listOf(intent(), GlobalAction(name = "back"))).touchesUiNodes())
    }

    @Test
    fun `safe plan can be cached`() {
        assertTrue(envelope().isSafeToCacheNow())
        assertTrue(
            envelope(status = EnvelopeStatus.CONTINUE, actions = listOf(intent(), DoneAction("xong")))
                .isSafeToCacheNow(),
        )
    }

    @Test
    fun `empty high risk confirm and webhook plans are never cached`() {
        assertFalse(envelope(actions = emptyList()).isSafeToCacheNow())
        assertFalse(envelope(risk = RiskLevel.HIGH).isSafeToCacheNow())
        assertFalse(envelope(actions = listOf(intent().copy(confirm = true))).isSafeToCacheNow())
        assertFalse(
            envelope(actions = listOf(intent().copy(fallback = intent("b").copy(confirm = true))))
                .isSafeToCacheNow(),
        )
        assertFalse(
            envelope(actions = listOf(WebhookAction(url = "https://example.com")))
                .isSafeToCacheNow(),
        )
    }

    @Test
    fun `medium risk without confirm is still cacheable but keeps guardrail at run time`() {
        // RiskLevel.MEDIUM không chặn cache; khi chạy lại, SafetyGuardrail vẫn duyệt từng bước.
        assertTrue(envelope(risk = RiskLevel.MEDIUM).isSafeToCacheNow())
        assertEquals(RiskLevel.MEDIUM, envelope(risk = RiskLevel.MEDIUM).risk)
    }
}
