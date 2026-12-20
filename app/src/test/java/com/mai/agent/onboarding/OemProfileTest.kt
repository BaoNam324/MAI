package com.mai.agent.onboarding

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OemProfileTest {

    @Test
    fun `detects Chinese OEM ROMs accurately`() {
        val iqoo = OemProfileDetector.detect(manufacturer = "vivo", brand = "iQOO")
        assertEquals(OemType.ORIGIN_OS, iqoo.type)
        assertTrue(iqoo.isChineseRom)

        val xiaomi = OemProfileDetector.detect(manufacturer = "Xiaomi", brand = "Redmi")
        assertEquals(OemType.HYPER_OS, xiaomi.type)
        assertTrue(xiaomi.isChineseRom)

        val pixel = OemProfileDetector.detect(manufacturer = "Google", brand = "google")
        assertEquals(OemType.PIXEL_AOSP, pixel.type)
        assertFalse(pixel.isChineseRom)
    }
}
