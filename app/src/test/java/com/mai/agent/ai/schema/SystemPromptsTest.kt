package com.mai.agent.ai.schema

import org.junit.Assert.assertTrue
import org.junit.Test

class SystemPromptsTest {

    @Test
    fun `every documented action example decodes and is shown to the AI`() {
        SystemPrompts.ACTION_EXAMPLES.forEach { json ->
            MaiJson.decodeFromString(AgentAction.serializer(), json)
            assertTrue(json in SystemPrompts.CORE_SCHEMA_PROMPT)
        }
    }
}
