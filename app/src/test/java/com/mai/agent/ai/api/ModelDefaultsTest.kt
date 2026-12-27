package com.mai.agent.ai.api

import org.junit.Assert.assertEquals
import org.junit.Test

class ModelDefaultsTest {

    @Test
    fun `retired models move to current defaults`() {
        assertEquals(ModelDefaults.CLAUDE, ModelDefaults.claude("claude-sonnet-4-20250514"))
        assertEquals(ModelDefaults.CLAUDE, ModelDefaults.claude("claude-3-5-sonnet-20241022"))
        assertEquals(ModelDefaults.GEMINI, ModelDefaults.gemini("gemini-2.5-flash"))
        assertEquals(ModelDefaults.OPENAI, ModelDefaults.openAi("gpt-4o-mini", "https://api.openai.com/v1"))
    }

    @Test
    fun `current and third party models are kept`() {
        assertEquals("claude-opus-5-6", ModelDefaults.claude("claude-opus-5-6"))
        assertEquals("gemini-3.6-flash", ModelDefaults.gemini("gemini-3.6-flash"))
        assertEquals("gpt-4o-mini", ModelDefaults.openAi("gpt-4o-mini", "http://192.168.1.5:8080/v1"))
        assertEquals("deepseek-chat", ModelDefaults.openAi("deepseek-chat", "https://api.deepseek.com/v1"))
    }
}
