package com.mai.agent.ai.schema

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RunPolicyTest {

    private val intent = IntentAction(action = "open_app", target = "youtube")

    private fun plan(
        status: EnvelopeStatus = EnvelopeStatus.DONE,
        actions: List<AgentAction> = listOf(intent),
        speak: String? = "Đã mở YouTube",
        thought: String? = null,
        risk: RiskLevel = RiskLevel.LOW,
    ) = ActionEnvelope(status = status, actions = actions, speak = speak, thought = thought, risk = risk)

    @Test
    fun `aborted by safety always stops the run`() {
        val followUp = decidePlanFollowUp(
            plan(status = EnvelopeStatus.CONTINUE),
            BatchOutcome(completedSteps = 1, abortedBySafety = true),
        )
        assertEquals(PlanFollowUp.Complete("Đã dừng theo yêu cầu an toàn."), followUp)
    }

    @Test
    fun `done plan completes with speak then summary then default`() {
        assertEquals(
            PlanFollowUp.Complete("Đã mở YouTube"),
            decidePlanFollowUp(plan(), BatchOutcome(1, finishedSummary = "tóm tắt")),
        )
        assertEquals(
            PlanFollowUp.Complete("tóm tắt"),
            decidePlanFollowUp(plan(speak = null), BatchOutcome(1, finishedSummary = "tóm tắt")),
        )
        assertEquals(
            PlanFollowUp.Complete("Đã xong."),
            decidePlanFollowUp(plan(speak = "  "), BatchOutcome(1)),
        )
        assertEquals(
            PlanFollowUp.Complete("Đã thực hiện lệnh từ bộ nhớ cục bộ."),
            decidePlanFollowUp(plan(speak = null), BatchOutcome(1), fromCache = true),
        )
    }

    @Test
    fun `done plan with a failing step reports the failure`() {
        val followUp = decidePlanFollowUp(plan(), BatchOutcome(0, failureMessage = "Không thể thực hiện bước 1"))
        assertEquals(PlanFollowUp.Fail("Không thể thực hiện bước 1"), followUp)
    }

    @Test
    fun `continue plan loops with a history note`() {
        val withThought = decidePlanFollowUp(
            plan(status = EnvelopeStatus.CONTINUE, thought = "Mở tìm kiếm rồi nhập từ khóa"),
            BatchOutcome(2),
        )
        assertEquals(PlanFollowUp.ContinueLoop("Mở tìm kiếm rồi nhập từ khóa"), withThought)

        val withoutThought = decidePlanFollowUp(
            plan(status = EnvelopeStatus.CONTINUE, speak = null, thought = null),
            BatchOutcome(3),
        )
        assertEquals(PlanFollowUp.ContinueLoop("Hoàn thành 3 bước"), withoutThought)

        val failedStep = decidePlanFollowUp(
            plan(status = EnvelopeStatus.CONTINUE),
            BatchOutcome(1, failureMessage = "Không thể thực hiện bước 2"),
        )
        assertEquals(PlanFollowUp.ContinueLoop("Lỗi bước: Không thể thực hiện bước 2"), failedStep)
    }

    @Test
    fun `continue plan carrying a done action completes early`() {
        val followUp = decidePlanFollowUp(
            plan(
                status = EnvelopeStatus.CONTINUE,
                speak = null,
                actions = listOf(intent, DoneAction(summary = "Đã bật đèn pin")),
            ),
            BatchOutcome(2, finishedSummary = "Đã bật đèn pin"),
        )
        assertEquals(PlanFollowUp.Complete("Đã bật đèn pin"), followUp)
    }

    @Test
    fun `ask user need vision and error statuses map correctly`() {
        assertEquals(
            PlanFollowUp.AskUser("Bạn muốn gửi cho ai?"),
            decidePlanFollowUp(plan(status = EnvelopeStatus.ASK_USER, speak = "Bạn muốn gửi cho ai?"), BatchOutcome()),
        )
        assertEquals(
            PlanFollowUp.AskUser("MAI cần bạn xác nhận thêm."),
            decidePlanFollowUp(plan(status = EnvelopeStatus.ASK_USER, speak = null, thought = null), BatchOutcome()),
        )
        assertEquals(
            PlanFollowUp.NeedVision,
            decidePlanFollowUp(plan(status = EnvelopeStatus.NEED_VISION, actions = emptyList()), BatchOutcome()),
        )
        assertEquals(
            PlanFollowUp.Fail("Hết pin"),
            decidePlanFollowUp(plan(status = EnvelopeStatus.ERROR, speak = "Hết pin"), BatchOutcome()),
        )
    }

    @Test
    fun `shouldRecordPlan only after a clean non vision run`() {
        assertTrue(shouldRecordPlan(plan(), BatchOutcome(1), visionActive = false))
        assertFalse(shouldRecordPlan(plan(), BatchOutcome(1), visionActive = true))
        assertFalse(shouldRecordPlan(plan(), BatchOutcome(0, failureMessage = "lỗi"), visionActive = false))
        assertFalse(shouldRecordPlan(plan(), BatchOutcome(0, abortedBySafety = true), visionActive = false))
    }

    @Test
    fun `shouldRecordPlan refuses unsafe or empty plans`() {
        assertFalse(shouldRecordPlan(plan(risk = RiskLevel.HIGH), BatchOutcome(1), visionActive = false))
        assertFalse(
            shouldRecordPlan(
                plan(actions = listOf(intent.copy(confirm = true))),
                BatchOutcome(1),
                visionActive = false,
            ),
        )
        assertFalse(
            shouldRecordPlan(
                plan(actions = listOf(WebhookAction(url = "https://example.com"))),
                BatchOutcome(1),
                visionActive = false,
            ),
        )
        assertFalse(shouldRecordPlan(plan(actions = emptyList()), BatchOutcome(0), visionActive = false))
    }
}
