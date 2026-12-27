package com.mai.agent.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Mặt tiền mỏng để giao diện (Settings) và lõi điều khiển điều khiển Local Action Cache
 * mà KHÔNG phải biết Room, và không bao giờ chạm DB trên Main Thread:
 * mọi thao tác chạy trên [Dispatchers.IO], kết quả trả về qua callback trên luồng gọi.
 */
class LocalCacheControl(private val cache: LocalActionCache) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Xóa toàn bộ kế hoạch đã lưu; [onDone] nhận true nếu xóa thành công. */
    fun clearAll(onDone: (Boolean) -> Unit = {}) {
        scope.launch {
            val ok = runCatching { cache.clearAll() }.isSuccess
            withContext(Dispatchers.Main.immediate) { onDone(ok) }
        }
    }

    /** Xóa kế hoạch của đúng 1 câu lệnh. */
    fun invalidate(goal: String, onDone: (Boolean) -> Unit = {}) {
        scope.launch {
            val ok = runCatching { cache.invalidate(goal) }.isSuccess
            withContext(Dispatchers.Main.immediate) { onDone(ok) }
        }
    }
}
