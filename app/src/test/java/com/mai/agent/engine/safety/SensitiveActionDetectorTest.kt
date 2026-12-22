package com.mai.agent.engine.safety

import com.mai.agent.ai.schema.ActionEnvelope
import com.mai.agent.ai.schema.ClickNodeAction
import com.mai.agent.ai.schema.RiskLevel
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SensitiveActionDetectorTest {

    @Test
    fun `flags banking apps and Vietnamese payment buttons`() {
        val env = ActionEnvelope(risk = RiskLevel.LOW)
        val click = ClickNodeAction(nodeId = 1)

        val bankCheck = SensitiveActionDetector.assess(
            envelope = env,
            action = click,
            currentPackage = "com.mservice.momotransfer",
            targetNodeLabel = "Tiếp tục",
        )
        assertTrue(bankCheck.requiresConfirmation)

        val payBtnCheck = SensitiveActionDetector.assess(
            envelope = env,
            action = click,
            currentPackage = "com.shopee.vn",
            targetNodeLabel = "Thanh toán ngay",
        )
        assertTrue(payBtnCheck.requiresConfirmation)
    }

    @Test
    fun `allows benign media navigation without confirmation`() {
        val env = ActionEnvelope(risk = RiskLevel.LOW)
        val click = ClickNodeAction(nodeId = 2)

        val safeCheck = SensitiveActionDetector.assess(
            envelope = env,
            action = click,
            currentPackage = "com.google.android.youtube",
            targetNodeLabel = "Tìm kiếm",
        )
        assertFalse(safeCheck.requiresConfirmation)
    }
}
