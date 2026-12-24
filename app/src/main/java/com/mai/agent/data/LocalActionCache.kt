package com.mai.agent.data

import com.mai.agent.ai.schema.ActionEnvelope
import com.mai.agent.ai.schema.MaiJson
import com.mai.agent.ai.schema.ScreenSnapshot
import com.mai.agent.ai.schema.isSafeToCacheNow
import com.mai.agent.ai.schema.touchesUiNodes

/**
 * Local Action Cache — lưu chuỗi hành động đã chạy thành công vào Room để lần sau
 * lặp lại lệnh mà KHÔNG gọi AI (chạy cục bộ <0.5s, kể cả khi không mạng).
 * Tự động invalidate khi chữ ký màn hình thay đổi hoặc kế hoạch chạy lỗi.
 *
 * Ranh giới an toàn:
 * - Không đọc/ghi cache cho lệnh rỗng hoặc màn hình không tin cậy ([isCacheableScreen]).
 * - Không lưu kế hoạch `risk == high`, hành động `confirm == true`, `webhook`, hay
 *   kế hoạch rỗng ([isSafeToCacheNow]) — các hành động đó luôn đi qua AI + SafetyGuardrail.
 * - TTL 30 ngày, tối đa [MAX_ENTRIES] dòng (xóa dòng cũ nhất khi vượt).
 *
 * Chỉ phụ thuộc vào [ActionCacheDao] và [MaiJson] — không import Android UI hay
 * Accessibility, nên test thuần JVM được với một DAO giả (in-memory map).
 */
data class CachedPlan(
    val envelope: ActionEnvelope,
    val screenSignature: String,
    val hitCount: Int,
)

class LocalActionCache(
    private val dao: ActionCacheDao,
    private val clock: () -> Long = System::currentTimeMillis,
) {

    /**
     * Tìm kế hoạch đã lưu cho (goal, snapshot).
     * Trả về null nếu: lệnh không có khóa ổn định, chưa có, đã quá hạn, màn hình
     * không đủ tin cậy, chữ ký lệch (với kế hoạch đụng node) hoặc JSON hỏng.
     * Các trường hợp hỏng/lệch đều xóa ngầm dòng đó để AI sinh lại kế hoạch mới.
     */
    suspend fun lookup(goal: String, snapshot: ScreenSnapshot): CachedPlan? {
        val key = commandKey(goal)
        if (key.isEmpty() || !isCacheableScreen(snapshot)) return null

        val entity = dao.findByCommand(key) ?: return null

        val expired = clock() - entity.updatedAtEpochMs > TTL_MS
        if (expired) {
            dao.deleteByCommand(key)
            return null
        }

        val envelope = decodeOrNull(entity.envelopeJson) ?: run {
            dao.deleteByCommand(key)
            return null
        }

        // Kế hoạch cũ được lưu trước khi có luật an toàn → không chạy lại.
        if (!envelope.isSafeToCacheNow()) {
            dao.deleteByCommand(key)
            return null
        }

        val denial = canReplayOn(
            cachedSignature = entity.screenSignature,
            touchesNodes = envelope.touchesUiNodes(),
            current = snapshot,
        )
        if (denial != null) {
            dao.deleteByCommand(key)
            return null
        }
        return CachedPlan(envelope, entity.screenSignature, entity.hitCount)
    }

    /**
     * Lưu (ghi đè) kế hoạch đã chạy thành công của AI.
     * Trả về true nếu đã lưu, false nếu bị từ chối (lệnh rỗng, màn hình không tin cậy,
     * hoặc kế hoạch không được phép cache vì lý do an toàn).
     */
    suspend fun record(goal: String, snapshot: ScreenSnapshot, envelope: ActionEnvelope): Boolean {
        val key = commandKey(goal)
        if (key.isEmpty() || !isCacheableScreen(snapshot)) return false
        if (!envelope.isSafeToCacheNow()) return false

        val existing = dao.findByCommand(key)
        dao.upsert(
            ActionCacheEntity(
                commandKey = key,
                screenSignature = screenSignature(snapshot),
                envelopeJson = MaiJson.encodeToString(ActionEnvelope.serializer(), envelope),
                hitCount = (existing?.hitCount ?: 0) + 1,
                updatedAtEpochMs = clock(),
            ),
        )
        dao.trimOldest(keep = MAX_ENTRIES)
        return true
    }

    /** Xóa 1 lệnh khỏi cache (người dùng sửa lại, hoặc bước chạy từ cache bị lỗi). */
    suspend fun invalidate(goal: String) {
        val key = commandKey(goal)
        if (key.isNotEmpty()) dao.deleteByCommand(key)
    }

    /** Xóa toàn bộ cache cục bộ. */
    suspend fun clearAll() {
        dao.clearAll()
    }

    private fun decodeOrNull(json: String): ActionEnvelope? =
        runCatching { MaiJson.decodeFromString(ActionEnvelope.serializer(), json) }.getOrNull()

    companion object {
        /** Kế hoạch cũ hơn 30 ngày bị coi là lỗi thời và bị xóa khi chạm tới. */
        const val TTL_MS: Long = 30L * 24L * 60L * 60L * 1000L

        /** Giới hạn số dòng để DB không phình trên máy RAM 4GB / bộ nhớ thấp. */
        const val MAX_ENTRIES: Int = 200
    }
}
