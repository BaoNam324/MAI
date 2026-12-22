package com.mai.agent.ai.api

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ClaudeApiProviderTest {

    @Test
    fun `validates sk-ant key prefix in isReady`() = runTest {
        val valid = ClaudeApiProvider(apiKeyProvider = { "sk-ant-api03-test" })
        val invalid = ClaudeApiProvider(apiKeyProvider = { "sk-proj-not-claude" })

        assertTrue(valid.isReady())
        assertFalse(invalid.isReady())
    }

    @Test
    fun `extracts text delta only from content_block_delta SSE frames`() {
        val deltaFrame = """{"type":"content_block_delta","index":0,"delta":{"type":"text_delta","text":"{\"v\":1}"}}"""
        val pingFrame = """{"type":"ping"}"""

        assertEquals("{\"v\":1}", ClaudeApiProvider.extractClaudeDelta(deltaFrame))
        assertNull(ClaudeApiProvider.extractClaudeDelta(pingFrame))
    }
}
