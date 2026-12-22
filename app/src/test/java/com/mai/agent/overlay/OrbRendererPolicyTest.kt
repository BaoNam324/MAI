package com.mai.agent.overlay

import org.junit.Assert.assertEquals
import org.junit.Test

class OrbRendererPolicyTest {

    @Test
    fun `uses AGSL only on API 33+ with normal RAM`() {
        assertEquals(
            OrbRendererKind.AGSL,
            OrbRendererPolicy.select(sdkInt = 33, isLowRam = false),
        )
        assertEquals(
            OrbRendererKind.AGSL,
            OrbRendererPolicy.select(sdkInt = 35, isLowRam = false),
        )
    }

    @Test
    fun `falls back to Canvas on API 26-32 or low RAM`() {
        assertEquals(
            OrbRendererKind.CANVAS,
            OrbRendererPolicy.select(sdkInt = 26, isLowRam = false),
        )
        assertEquals(
            OrbRendererKind.CANVAS,
            OrbRendererPolicy.select(sdkInt = 32, isLowRam = false),
        )
        assertEquals(
            OrbRendererKind.CANVAS,
            OrbRendererPolicy.select(sdkInt = 33, isLowRam = true),
        )
    }
}
