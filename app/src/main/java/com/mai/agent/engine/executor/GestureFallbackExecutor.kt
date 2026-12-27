package com.mai.agent.engine.executor

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * Priority 3 Executor: Ultra-short dispatchGesture fallback (20-30ms tap, ~180ms swipe)
 * using normalized 0..1000 coordinates safely clamped to screen bounds.
 */
class GestureFallbackExecutor(
    private val service: AccessibilityService,
    private val screenSizeProvider: () -> Pair<Int, Int>,
) {
    suspend fun tap(xNorm: Int, yNorm: Int, durationMs: Long = 25L): Boolean {
        val (w, h) = screenSizeProvider()
        val x = denormalize(xNorm, w)
        val y = denormalize(yNorm, h)
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs.coerceIn(15L, 200L))
        return dispatch(GestureDescription.Builder().addStroke(stroke).build())
    }

    suspend fun swipe(
        x1Norm: Int,
        y1Norm: Int,
        x2Norm: Int,
        y2Norm: Int,
        durationMs: Long = 180L,
    ): Boolean {
        val (w, h) = screenSizeProvider()
        val x1 = denormalize(x1Norm, w)
        val y1 = denormalize(y1Norm, h)
        val x2 = denormalize(x2Norm, w)
        val y2 = denormalize(y2Norm, h)
        val path = Path().apply {
            moveTo(x1, y1)
            lineTo(x2, y2)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs.coerceIn(60L, 1200L))
        return dispatch(GestureDescription.Builder().addStroke(stroke).build())
    }

    /** Đổi toạ độ chuẩn hóa 0..1000 sang pixel (dùng để soi nhãn nút trước khi bấm). */
    fun toScreenPx(xNorm: Int, yNorm: Int): Pair<Int, Int> {
        val (w, h) = screenSizeProvider()
        return denormalize(xNorm, w).toInt() to denormalize(yNorm, h).toInt()
    }

    private suspend fun dispatch(gesture: GestureDescription): Boolean =
        suspendCancellableCoroutine { cont ->
            val accepted = service.dispatchGesture(
                gesture,
                object : AccessibilityService.GestureResultCallback() {
                    override fun onCompleted(gestureDescription: GestureDescription?) {
                        if (cont.isActive) cont.resume(true)
                    }

                    override fun onCancelled(gestureDescription: GestureDescription?) {
                        if (cont.isActive) cont.resume(false)
                    }
                },
                null,
            )
            if (!accepted && cont.isActive) {
                cont.resume(false)
            }
        }

    private fun denormalize(norm: Int, maxPx: Int): Float {
        val safeMax = maxPx.coerceAtLeast(2)
        val clamped = norm.coerceIn(0, 1000)
        return ((clamped / 1000f) * safeMax).coerceIn(1f, (safeMax - 1).toFloat())
    }
}
