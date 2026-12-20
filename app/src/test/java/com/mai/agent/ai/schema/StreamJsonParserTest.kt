package com.mai.agent.ai.schema

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class StreamJsonParserTest {

    @Test
    fun `extracts first balanced json object immediately for early stream abort`() {
        val parser = StreamJsonParser()

        assertNull(parser.feed("```json\n{\"v\":1,\"gen\":3,"))
        assertNull(parser.feed("\"status\":\"done\",\"speak\":\"Xong {ok}\","))
        val envelope = parser.feedAndDecode("\"actions\":[{\"type\":\"done\",\"summary\":\"OK\"}]} trailing text")

        assertNotNull(envelope)
        assertEquals(EnvelopeStatus.DONE, envelope!!.status)
        assertEquals("Xong {ok}", envelope.speak)
        assertEquals(1, envelope.actions.size)
    }
}
