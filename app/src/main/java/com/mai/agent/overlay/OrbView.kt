package com.mai.agent.overlay

import android.app.ActivityManager
import android.content.Context
import android.graphics.Canvas
import android.os.Build
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import androidx.annotation.RequiresApi
import com.mai.agent.voice.VoicePhase
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

/**
 * Quả cầu năng lượng nổi, kéo được, vẽ bằng AGSL (API 33+) hoặc Canvas fallback.
 * Chạm: bắt đầu/dừng nghe. Nhấn giữ: mở thanh nhập lệnh kính mờ.
 * Không tạo View mới mỗi frame; mọi biến dạng vẽ trực tiếp trong onDraw.
 */
class OrbView(
    context: Context,
    private val onTap: () -> Unit,
    private val onLongPress: () -> Unit,
) : View(context) {

    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val longPressTimeout = ViewConfiguration.getLongPressTimeout().toLong()

    private var renderer: OrbRenderer = createRenderer(context)
    private var phase: VoicePhase = VoicePhase.IDLE
    private var energy = 0f
    private var energyTarget = 0f
    private var animating = false

    private var downRawX = 0f
    private var downRawY = 0f
    private var downParamsX = 0f
    private var downParamsY = 0f
    private var downTime = 0L
    private var dragged = false

    private var windowManager: WindowManager? = null
    private var windowParams: WindowManager.LayoutParams? = null

    private val frame = object : Runnable {
        override fun run() {
            val t = SystemClock.elapsedRealtime() / 1_000f
            val breathing = when (phase) {
                VoicePhase.THINKING -> 0.13f + 0.06f * sin(t * 2.4f)
                VoicePhase.SPEAKING -> 0.17f + 0.09f * sin(t * 4.1f)
                else -> 0f
            }
            val target = max(energyTarget, breathing)
            energy += (target - energy) * 0.16f
            invalidate()

            val stillMoving = phase != VoicePhase.IDLE || energy > 0.012f
            if (isAttachedToWindow && stillMoving) {
                postOnAnimation(this)
            } else {
                animating = false
            }
        }
    }

    init {
        isClickable = true
        isFocusable = false
        contentDescription = "Quả cầu MAI. Chạm để nói chuyện với trợ lý."
        accessibilityLiveRegion = ACCESSIBILITY_LIVE_REGION_POLITE
    }

    fun attachWindowManager(manager: WindowManager, params: WindowManager.LayoutParams) {
        windowManager = manager
        windowParams = params
    }

    fun setRms(rms: Float) {
        energyTarget = rms.coerceIn(0f, 1f)
        ensureAnimating()
    }

    fun setPhase(newPhase: VoicePhase) {
        phase = newPhase
        contentDescription = when (newPhase) {
            VoicePhase.LISTENING -> "MAI đang nghe. Chạm để dừng."
            VoicePhase.THINKING -> "MAI đang suy nghĩ."
            VoicePhase.SPEAKING -> "MAI đang nói. Chạm để ngắt lời."
            VoicePhase.NEEDS_USER -> "MAI cần bạn xác nhận."
            VoicePhase.ERROR -> "MAI gặp lỗi. Chạm để thử lại."
            VoicePhase.IDLE -> "Quả cầu MAI. Chạm để nói chuyện với trợ lý."
        }
        ensureAnimating()
        invalidate()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        ensureAnimating()
    }

    override fun onDetachedFromWindow() {
        animating = false
        removeCallbacks(frame)
        removeCallbacks(longPressRunnable)
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        renderer.draw(canvas, width, height, energy, phase, SystemClock.elapsedRealtimeNanos())
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downRawX = event.rawX
                downRawY = event.rawY
                downParamsX = windowParams?.x?.toFloat() ?: 0f
                downParamsY = windowParams?.y?.toFloat() ?: 0f
                downTime = event.eventTime
                dragged = false
                parent?.requestDisallowInterceptTouchEvent(true)
                postDelayed(longPressRunnable, longPressTimeout)
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                val dx = event.rawX - downRawX
                val dy = event.rawY - downRawY
                if (!dragged && hypot(dx, dy) > touchSlop) {
                    dragged = true
                    removeCallbacks(longPressRunnable)
                }
                if (dragged) {
                    updateWindowPosition(downParamsX + dx, downParamsY + dy)
                }
                return true
            }

            MotionEvent.ACTION_UP -> {
                removeCallbacks(longPressRunnable)
                val isTap = !dragged && (event.eventTime - downTime) < longPressTimeout
                if (isTap) performClick()
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                removeCallbacks(longPressRunnable)
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        super.performClick()
        performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        onTap()
        return true
    }

    private val longPressRunnable = Runnable {
        if (!dragged) {
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            onLongPress()
        }
    }

    private fun updateWindowPosition(x: Float, y: Float) {
        val params = windowParams ?: return
        val manager = windowManager ?: return
        val maxX = (screenWidth - width).coerceAtLeast(0)
        val maxY = (screenHeight - height).coerceAtLeast(0)
        params.x = x.toInt().coerceIn(0, maxX)
        params.y = y.toInt().coerceIn(0, maxY)
        runCatching { manager.updateViewLayout(this, params) }
    }

    private val screenWidth: Int
        get() = resources.displayMetrics.widthPixels

    private val screenHeight: Int
        get() = resources.displayMetrics.heightPixels

    private fun ensureAnimating() {
        if (!animating && isAttachedToWindow) {
            animating = true
            postOnAnimation(frame)
        }
    }

    private fun createRenderer(context: Context): OrbRenderer =
        if (Build.VERSION.SDK_INT >= 33) {
            Api33Impl.createRenderer(context)
        } else {
            CanvasOrbRenderer()
        }

    @RequiresApi(33)
    private object Api33Impl {
        fun createRenderer(context: Context): OrbRenderer {
            val lowRam = (context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager)
                ?.isLowRamDevice == true
            return if (OrbRendererPolicy.select(Build.VERSION.SDK_INT, lowRam) == OrbRendererKind.AGSL) {
                AgslOrbRenderer()
            } else {
                CanvasOrbRenderer()
            }
        }
    }
}
