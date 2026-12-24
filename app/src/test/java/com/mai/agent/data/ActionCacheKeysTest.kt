package com.mai.agent.data

import com.mai.agent.ai.schema.ScreenSnapshot
import com.mai.agent.ai.schema.UiNodeSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ActionCacheKeysTest {

    @Test
    fun `commandKey strips wake phrase and punctuation but keeps vietnamese diacritics`() {
        assertEquals("mở youtube", commandKey("Mai ơi mở youtube!"))
        assertEquals("mở youtube", commandKey("  MỞ   YOUTUBE  "))
        assertEquals("bật đèn pin", commandKey("bật đèn pin."))
        assertEquals("mở cài đặt", commandKey("MAI, mở cài đặt"))
        assertEquals("gọi cho mẹ", commandKey("ok mai gọi cho mẹ."))
        assertEquals("mở youtube", commandKey("“Mở YouTube”"))
        assertEquals("xem thời tiết", commandKey("Hey Mai — xem thời tiết…"))
    }

    @Test
    fun `commandKey returns empty for noise only`() {
        assertEquals("", commandKey("MAI"))
        assertEquals("", commandKey("ơi"))
        assertEquals("", commandKey("um..."))
        assertEquals("", commandKey("   "))
        assertEquals("", commandKey("Mai ơi"))
        assertEquals("", commandKey("?!"))
    }

    @Test
    fun `commandKey does not collapse words that merely resemble wake phrase`() {
        assertEquals("mail cho sếp", commandKey("mail cho sếp"))
        assertEquals("mài", commandKey("mài"))
        // "mai" chỉ bị cắt khi đứng đầu câu và có ranh giới từ.
        assertEquals("mai/mở app", commandKey("mai/mở app"))
        assertEquals("mở app mai", commandKey("mở app mai"))
        assertEquals("báo thức 6 giờ sáng mai", commandKey("báo thức 6 giờ sáng mai"))
        assertEquals("mở mai", commandKey("Mở MAI"))
    }

    private fun snapshot(
        pkg: String = "com.example.app",
        activity: String? = "Main",
        nodes: List<UiNodeSummary> = listOf(
            UiNodeSummary(1, "Button", "OK", 100, 200, clickable = true),
            UiNodeSummary(2, "EditText", "", 300, 400, editable = true),
        ),
    ) = ScreenSnapshot(packageName = pkg, activityName = activity, generation = 1, nodes = nodes)

    @Test
    fun `screenSignature is stable for identical screens`() {
        val a = snapshot()
        val b = snapshot()
        assertEquals(screenSignature(a), screenSignature(b))
        assertEquals(8, screenSignature(a).length)
    }

    @Test
    fun `screenSignature changes when a node label changes`() {
        val a = snapshot(nodes = listOf(UiNodeSummary(1, "Button", "OK", 100, 200)))
        val b = snapshot(nodes = listOf(UiNodeSummary(1, "Button", "Cancel", 100, 200)))
        assertNotEquals(screenSignature(a), screenSignature(b))
    }

    @Test
    fun `screenSignature changes when package or activity changes`() {
        val a = snapshot(activity = "Main")
        val b = snapshot(activity = "Settings")
        val c = snapshot(pkg = "com.other.app", activity = "Main")
        assertNotEquals(screenSignature(a), screenSignature(b))
        assertNotEquals(screenSignature(a), screenSignature(c))
    }

    @Test
    fun `screenSignature ignores coordinates and generation`() {
        val a = ScreenSnapshot(
            packageName = "com.example.app",
            activityName = "Main",
            generation = 1,
            nodes = listOf(UiNodeSummary(1, "Button", "OK", 100, 200, clickable = true)),
        )
        val b = a.copy(
            generation = 99,
            keyboardOpen = true,
            nodes = listOf(UiNodeSummary(1, "Button", "OK", 140, 260, clickable = true)),
        )
        assertEquals(screenSignature(a), screenSignature(b))
    }

    @Test
    fun `isCacheableScreen rejects unknown package and empty tree`() {
        assertEquals(true, isCacheableScreen(snapshot()))
        assertEquals(false, isCacheableScreen(snapshot(pkg = UNKNOWN_PACKAGE)))
        assertEquals(false, isCacheableScreen(snapshot(pkg = "")))
        assertEquals(false, isCacheableScreen(snapshot(nodes = emptyList())))
    }

    @Test
    fun `canReplayOn requires exact signature for node plans but not for intent plans`() {
        val cached = screenSignature(snapshot())
        val sameScreen = snapshot()
        val otherScreen = snapshot(activity = "Settings")
        val noTree = snapshot(pkg = UNKNOWN_PACKAGE, nodes = emptyList())

        assertNull(canReplayOn(cached, touchesNodes = true, current = sameScreen))
        assertEquals(
            "screen_signature_changed",
            canReplayOn(cached, touchesNodes = true, current = otherScreen),
        )
        assertNull(canReplayOn(cached, touchesNodes = false, current = otherScreen))
        assertEquals(
            "screen_not_cacheable",
            canReplayOn(cached, touchesNodes = false, current = noTree),
        )
    }
}
