package com.mai.agent.voice

import org.junit.Assert.assertEquals
import org.junit.Test

class VoiceCommandNormalizerTest {

    @Test
    fun `strips vietnamese wake phrase and punctuation`() {
        assertEquals(
            "mở cài đặt",
            VoiceCommandNormalizer.normalize("MAI ơi mở cài đặt!"),
        )
        assertEquals(
            "mở youtube",
            VoiceCommandNormalizer.normalize("ok mai mở youtube"),
        )
        assertEquals(
            "gọi cho mẹ",
            VoiceCommandNormalizer.normalize("chào Mai, gọi cho mẹ."),
        )
    }

    @Test
    fun `returns empty for only noise or wake word`() {
        assertEquals("", VoiceCommandNormalizer.normalize("MAI"))
        assertEquals("", VoiceCommandNormalizer.normalize("ơi"))
        assertEquals("", VoiceCommandNormalizer.normalize("um..."))
        assertEquals("", VoiceCommandNormalizer.normalize("   "))
    }

    @Test
    fun `does not cut words that only look similar to wake phrase`() {
        assertEquals("mài", VoiceCommandNormalizer.normalize("mài"))
        assertEquals("mail cho sếp", VoiceCommandNormalizer.normalize("mail cho sếp"))
    }

    @Test
    fun `collapses whitespace`() {
        assertEquals("mở youtube", VoiceCommandNormalizer.normalize("  mở   youtube  "))
    }
}
