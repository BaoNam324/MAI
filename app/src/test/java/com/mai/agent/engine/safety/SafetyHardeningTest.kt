package com.mai.agent.engine.safety

import com.mai.agent.ai.schema.ActionEnvelope
import com.mai.agent.ai.schema.AgentAction
import com.mai.agent.ai.schema.ClickNodeAction
import com.mai.agent.ai.schema.SwipeXyAction
import com.mai.agent.ai.schema.TapXyAction
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SafetyHardeningTest {

    private fun needsConfirm(action: AgentAction, pkg: String, label: String = "") =
        SensitiveActionDetector.assess(ActionEnvelope(), action, pkg, label).requiresConfirmation

    @Test
    fun `coordinate taps and swipes in banking apps need confirmation`() {
        assertTrue(needsConfirm(TapXyAction(500, 900), "com.mservice.momotransfer"))
        assertTrue(needsConfirm(SwipeXyAction(100, 900, 900, 900), "com.VCB"))
        assertFalse(needsConfirm(TapXyAction(500, 900), "com.google.android.youtube"))
    }

    @Test
    fun `bare send and delete buttons need confirmation but history labels do not`() {
        assertTrue(needsConfirm(ClickNodeAction(1), "com.zing.zalo", "Gửi"))
        assertTrue(needsConfirm(ClickNodeAction(1), "com.google.android.apps.photos", "Xoá"))
        assertFalse(needsConfirm(ClickNodeAction(1), "com.zing.zalo", "Đã gửi"))
    }

    @Test
    fun `unanswered confirmation is denied after timeout`() = runBlocking {
        val guardrail = SafetyGuardrail(confirmationTimeoutMs = 50L)
        val approved = guardrail.approveIfNeeded(ActionEnvelope(), ClickNodeAction(1, confirm = true), "com.example")
        assertFalse(approved)
        assertNull(guardrail.pendingConfirmation.value)
    }
}
