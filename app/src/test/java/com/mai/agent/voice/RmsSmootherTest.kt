package com.mai.agent.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RmsSmootherTest {

    @Test
    fun `low pass moves toward target without overshooting`() {
        val smoother = RmsSmoother(alpha = 0.5f)
        val first = smoother.smooth(1f)
        assertEquals(0.5f, first, 0.001f)

        var value = first
        repeat(10) { value = smoother.smooth(1f) }
        assertEquals(1f, value, 0.01f)
        assertTrue(value <= 1f)
    }

    @Test
    fun `clamps out of range target`() {
        val smoother = RmsSmoother(alpha = 1f)
        assertEquals(0f, smoother.smooth(-5f), 0.001f)
        assertEquals(1f, smoother.smooth(12f), 0.001f)
    }

    @Test
    fun `reset clears energy`() {
        val smoother = RmsSmoother(alpha = 1f)
        smoother.smooth(0.9f)
        smoother.reset()
        assertEquals(0f, smoother.smooth(0f), 0.001f)
    }
}

class RmsNormalizerTest {

    @Test
    fun `maps positive and negative db into 0 to 1`() {
        assertEquals(0.5f, RmsNormalizer.normalize(5f), 0.001f)
        assertEquals(0.8f, RmsNormalizer.normalize(-2f), 0.001f)
        assertEquals(1f, RmsNormalizer.normalize(20f), 0.001f)
        assertEquals(0f, RmsNormalizer.normalize(Float.NaN), 0.001f)
    }
}
