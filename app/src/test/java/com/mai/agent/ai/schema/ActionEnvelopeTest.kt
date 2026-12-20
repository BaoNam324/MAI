package com.mai.agent.ai.schema

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ActionEnvelopeTest {

    @Test
    fun `decodes batch with node_id intent and fallback cleanly`() {
        val raw = """
            {
              "v": 1,
              "gen": 14,
              "status": "continue",
              "thought": "Mở tìm kiếm và nhập từ khóa tiếng Việt",
              "speak": "Đang tìm nhạc cho bạn.",
              "risk": "low",
              "actions": [
                {
                  "type": "click_node",
                  "node_id": 1,
                  "wait": "window_change",
                  "timeout_ms": 1800,
                  "fallback": { "type": "tap_xy", "x": 872, "y": 78 }
                },
                {
                  "type": "set_text",
                  "node_id": 2,
                  "text": "nhạc lofi học bài",
                  "submit": true
                },
                {
                  "type": "intent",
                  "action": "open_url",
                  "target": "https://youtube.com"
                }
              ]
            }
        """.trimIndent()

        val envelope = MaiJson.decodeFromString(ActionEnvelope.serializer(), raw)
        assertEquals(1, envelope.v)
        assertEquals(14L, envelope.gen)
        assertEquals(EnvelopeStatus.CONTINUE, envelope.status)
        assertEquals(3, envelope.actions.size)

        val click = envelope.actions[0] as ClickNodeAction
        assertEquals(1, click.nodeId)
        assertTrue(click.fallback is TapXyAction)
        assertEquals(872, (click.fallback as TapXyAction).x)

        val setText = envelope.actions[1] as SetTextAction
        assertEquals("nhạc lofi học bài", setText.text)
        assertTrue(setText.submit)
    }

    @Test
    fun `screen snapshot formats compact indexed UI tree`() {
        val snapshot = ScreenSnapshot(
            packageName = "com.google.android.youtube",
            generation = 7,
            nodes = listOf(
                UiNodeSummary(1, "btn", "Tìm kiếm", 870, 80, clickable = true),
                UiNodeSummary(2, "list", "", 500, 500, scrollable = true),
            ),
        )
        val prompt = snapshot.toCompactPrompt()
        assertTrue(prompt.contains("PKG: com.google.android.youtube"))
        assertTrue(prompt.contains("SCROLL: [2]"))
        assertTrue(prompt.contains("[1] btn \"Tìm kiếm\" (870,80)"))
    }
}
