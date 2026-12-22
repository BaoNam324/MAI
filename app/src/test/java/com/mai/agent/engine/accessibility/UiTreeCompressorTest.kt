package com.mai.agent.engine.accessibility

import org.junit.Assert.assertEquals
import org.junit.Test

class UiTreeCompressorTest {

    @Test
    fun `normalizes coordinates cleanly within 0 to 1000`() {
        assertEquals(0, UiTreeCompressor.normalizeCoord(-20, 1080))
        assertEquals(500, UiTreeCompressor.normalizeCoord(540, 1080))
        assertEquals(1000, UiTreeCompressor.normalizeCoord(2600, 2400))
    }

    @Test
    fun `infers compact semantic roles`() {
        assertEquals("edit", UiTreeCompressor.inferShortRole("android.widget.EditText", editable = true, clickable = true, scrollable = false))
        assertEquals("btn", UiTreeCompressor.inferShortRole("android.widget.Button", editable = false, clickable = true, scrollable = false))
        assertEquals("list", UiTreeCompressor.inferShortRole("androidx.recyclerview.widget.RecyclerView", editable = false, clickable = false, scrollable = true))
        assertEquals("icon", UiTreeCompressor.inferShortRole("android.widget.ImageView", editable = false, clickable = true, scrollable = false))
    }
}
