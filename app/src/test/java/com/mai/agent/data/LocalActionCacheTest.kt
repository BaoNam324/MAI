package com.mai.agent.data

import com.mai.agent.ai.schema.ActionEnvelope
import com.mai.agent.ai.schema.ClickNodeAction
import com.mai.agent.ai.schema.EnvelopeStatus
import com.mai.agent.ai.schema.IntentAction
import com.mai.agent.ai.schema.MaiJson
import com.mai.agent.ai.schema.RiskLevel
import com.mai.agent.ai.schema.ScreenSnapshot
import com.mai.agent.ai.schema.UiNodeSummary
import com.mai.agent.ai.schema.WaitMode
import com.mai.agent.ai.schema.WebhookAction
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalActionCacheTest {

    /** DAO giả lưu trong RAM (MutableMap) để test thuần JVM, không cần Room/Android. */
    private class FakeActionCacheDao : ActionCacheDao {
        val store = LinkedHashMap<String, ActionCacheEntity>()

        override suspend fun findByCommand(commandKey: String): ActionCacheEntity? = store[commandKey]

        override suspend fun upsert(entry: ActionCacheEntity) {
            // Giống OnConflictStrategy.REPLACE: giữ vị trí và nội dung mới nhất.
            store[entry.commandKey] = entry
        }

        override suspend fun deleteByCommand(commandKey: String) {
            store.remove(commandKey)
        }

        override suspend fun trimOldest(keep: Int) {
            if (keep <= 0) {
                store.clear()
                return
            }
            val victims = store.values
                .sortedWith(compareByDescending<ActionCacheEntity> { it.updatedAtEpochMs }.thenBy { it.commandKey })
                .drop(keep)
                .map { it.commandKey }
            victims.forEach { store.remove(it) }
        }

        override suspend fun clearAll() {
            store.clear()
        }
    }

    private var nowMs = 1_700_000_000_000L
    private val dao = FakeActionCacheDao()
    private val cache = LocalActionCache(dao, clock = { nowMs })

    private fun snap(pkg: String = "com.example.app", activity: String? = "Main") =
        ScreenSnapshot(
            packageName = pkg,
            activityName = activity,
            generation = 1,
            nodes = listOf(UiNodeSummary(1, "Button", "OK", 100, 200, clickable = true)),
        )

    private fun intentPlan(
        target: String = "youtube",
        status: EnvelopeStatus = EnvelopeStatus.DONE,
        speak: String = "Đã mở YouTube",
    ) = ActionEnvelope(
        status = status,
        speak = speak,
        actions = listOf(IntentAction(action = "open_app", target = target)),
    )

    /** Kế hoạch có đụng node UI → chỉ chạy lại được trên đúng màn hình lúc ghi. */
    private fun nodePlan() = ActionEnvelope(
        status = EnvelopeStatus.DONE,
        speak = "Đã bấm OK",
        actions = listOf(ClickNodeAction(nodeId = 1)),
    )

    @Test
    fun `lookup returns null when nothing cached`() = runTest {
        assertNull(cache.lookup("mở youtube", snap()))
    }

    @Test
    fun `record then lookup returns same envelope and increments hit count`() = runTest {
        val env = intentPlan()
        assertTrue(cache.record("Mai ơi mở youtube!", snap(), env))

        val found = cache.lookup("  mở   youtube  ", snap())
        assertEquals(env, found?.envelope)
        assertEquals(1, found?.hitCount ?: -1)

        // Ghi lần 2 → hitCount tăng, vẫn tìm thấy.
        cache.record("mở youtube", snap(), env)
        assertEquals(2, cache.lookup("mở youtube", snap())?.hitCount ?: -1)
    }

    @Test
    fun `node plan is invalidated when screen signature changes`() = runTest {
        cache.record("bấm ok", snap(activity = "Main"), nodePlan())

        // Màn hình đổi (activity khác) → coi như không có, và xóa ngầm.
        assertNull(cache.lookup("bấm ok", snap(activity = "Settings")))
        // Sau khi invalidate ngầm, lookup trên màn hình cũ cũng null (AI sẽ sinh lại).
        assertNull(cache.lookup("bấm ok", snap(activity = "Main")))
    }

    @Test
    fun `intent plan still replays on another readable screen`() = runTest {
        cache.record("mở youtube", snap(pkg = "com.example.app"), intentPlan())

        val found = cache.lookup("mở youtube", snap(pkg = "com.other.app", activity = "Khác"))
        val action = found?.envelope?.actions?.firstOrNull() as? IntentAction
        assertEquals("youtube", action?.target)
    }

    @Test
    fun `nothing is cached or replayed on unreadable screen`() = runTest {
        val unknown = snap(pkg = UNKNOWN_PACKAGE)
        val canvas = snap(pkg = "com.game.app").copy(nodes = emptyList())

        assertFalse(cache.record("mở youtube", unknown, intentPlan()))
        assertFalse(cache.record("mở youtube", canvas, intentPlan()))
        assertTrue(dao.store.isEmpty())

        // Có sẵn dữ liệu nhưng màn hình hiện tại không đọc được → không dùng.
        cache.record("mở youtube", snap(), intentPlan())
        assertNull(cache.lookup("mở youtube", unknown))
        assertNull(cache.lookup("mở youtube", canvas))
        assertEquals(1, dao.store.size)
    }

    @Test
    fun `empty command is never cached`() = runTest {
        assertFalse(cache.record("Mai ơi", snap(), intentPlan()))
        assertNull(cache.lookup("Mai ơi", snap()))
        assertTrue(dao.store.isEmpty())
    }

    @Test
    fun `lookup deletes and returns null on corrupt json`() = runTest {
        val bad = ActionCacheEntity(
            commandKey = "mở youtube",
            screenSignature = screenSignature(snap()),
            envelopeJson = "{bad json",
        )
        val badDao = FakeActionCacheDao()
        badDao.store[bad.commandKey] = bad
        val badCache = LocalActionCache(badDao, clock = { nowMs })

        assertNull(badCache.lookup("mở youtube", snap()))
        assertTrue("dòng hỏng phải bị xóa", badDao.store.isEmpty())
    }

    @Test
    fun `expired entry is dropped`() = runTest {
        cache.record("mở youtube", snap(), intentPlan())
        nowMs += LocalActionCache.TTL_MS + 1L
        assertNull(cache.lookup("mở youtube", snap()))
        assertTrue(dao.store.isEmpty())
    }

    @Test
    fun `unsafe plans are refused and never stored`() = runTest {
        val highRisk = intentPlan().copy(risk = RiskLevel.HIGH)
        val confirm = intentPlan().copy(
            actions = listOf(IntentAction(action = "open_app", target = "x", confirm = true)),
        )
        val webhook = intentPlan().copy(
            actions = listOf(WebhookAction(url = "https://example.com/hook", wait = WaitMode.NONE)),
        )
        val empty = intentPlan().copy(actions = emptyList())

        assertFalse(cache.record("lệnh 1", snap(), highRisk))
        assertFalse(cache.record("lệnh 2", snap(), confirm))
        assertFalse(cache.record("lệnh 3", snap(), webhook))
        assertFalse(cache.record("lệnh 4", snap(), empty))
        assertTrue(dao.store.isEmpty())
    }

    @Test
    fun `legacy unsafe row in db is deleted instead of replayed`() = runTest {
        val unsafe = intentPlan().copy(risk = RiskLevel.HIGH)
        dao.store["chuyển khoản"] = ActionCacheEntity(
            commandKey = "chuyển khoản",
            screenSignature = screenSignature(snap()),
            envelopeJson = MaiJson.encodeToString(ActionEnvelope.serializer(), unsafe),
        )
        assertNull(cache.lookup("chuyển khoản", snap()))
        assertTrue(dao.store.isEmpty())
    }

    @Test
    fun `entry count is capped dropping the oldest`() = runTest {
        val total = LocalActionCache.MAX_ENTRIES + 5
        repeat(total) { index ->
            nowMs += 1_000L
            cache.record("lệnh số $index", snap(), intentPlan(target = "app$index"))
        }
        assertEquals(LocalActionCache.MAX_ENTRIES, dao.store.size)
        // 5 lệnh cũ nhất đã bị loại, lệnh mới nhất vẫn còn.
        assertNull(cache.lookup("lệnh số 0", snap()))
        val newest = cache.lookup("lệnh số ${total - 1}", snap())
        assertEquals("app${total - 1}", (newest?.envelope?.actions?.first() as? IntentAction)?.target)
    }

    @Test
    fun `invalidate and clearAll remove entries`() = runTest {
        cache.record("mở youtube", snap(), intentPlan())
        cache.invalidate("mở youtube")
        assertNull(cache.lookup("mở youtube", snap()))

        cache.record("bật đèn pin", snap(), intentPlan(target = "flashlight"))
        cache.clearAll()
        assertNull(cache.lookup("bật đèn pin", snap()))
        assertTrue(dao.store.isEmpty())
    }

    @Test
    fun `invalidate ignores empty commands without touching other rows`() = runTest {
        cache.record("mở youtube", snap(), intentPlan())
        cache.invalidate("Mai ơi")
        assertEquals(1, dao.store.size)
    }
}
