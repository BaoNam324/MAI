package com.mai.agent.engine.vision

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VisionScalePolicyTest {

    @Test
    fun `keeps small screens untouched`() {
        assertEquals(800 to 600, VisionScalePolicy.targetSize(800, 600))
        assertEquals(1080 to 1920, VisionScalePolicy.targetSize(1080, 1920))
    }

    @Test
    fun `shrinks long edge to 1080 keeping aspect ratio`() {
        // 1080x2400 -> scale 0.45 -> 486x1080
        assertEquals(486 to 1080, VisionScalePolicy.targetSize(1080, 2400))
        // 2160x3840 -> scale 0.28125 -> 607x1080
        assertEquals(607 to 1080, VisionScalePolicy.targetSize(2160, 3840))
        // Landscape 2400x1080 -> 1080x486
        assertEquals(1080 to 486, VisionScalePolicy.targetSize(2400, 1080))
    }

    @Test
    fun `never returns zero size for valid input`() {
        val (w, h) = VisionScalePolicy.targetSize(5000, 3)
        assertTrue(w >= 1 && h >= 1)
    }

    @Test
    fun `handles invalid dimensions`() {
        assertEquals(0 to 0, VisionScalePolicy.targetSize(0, 1000))
        assertEquals(0 to 0, VisionScalePolicy.targetSize(-5, 800))
    }

    @Test
    fun `shouldDownscale matches policy`() {
        assertFalse(VisionScalePolicy.shouldDownscale(720, 1280))
        assertTrue(VisionScalePolicy.shouldDownscale(1440, 3200))
        assertFalse(VisionScalePolicy.shouldDownscale(0, 0))
    }
}
