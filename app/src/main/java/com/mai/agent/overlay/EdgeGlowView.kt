package com.mai.agent.overlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.os.SystemClock
import android.view.View
import com.mai.agent.voice.VoicePhase
import kotlin.math.sin

/**
 * Viền màn hình phát sáng khi AI đang tự điều khiển.
 * View trong suốt, không nhận chạm, chỉ vẽ ở 4 cạnh để tránh phễu Fullscreen blur.
 */
class EdgeGlowView(context: Context) : View(context) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var active = false
    private var accent: Int = Color.rgb(129, 140, 248)
    private var animating = false

    private val frame = object : Runnable {
        override fun run() {
            val t = SystemClock.elapsedRealtime() / 1_000f
            paint.alpha = (150 + 45 * sin(t * 2.2f)).toInt().coerceIn(60, 220)
            invalidate()
            if (active) postOnAnimation(this) else animating = false
        }
    }

    fun setActive(isActive: Boolean, color: Int = accent) {
        val colorChanged = accent != color
        accent = color
        if (isActive == active) {
            visibility = if (active) VISIBLE else GONE
            if (active && colorChanged) invalidate()
            return
        }
        active = isActive
        visibility = if (active) VISIBLE else GONE
        if (active) {
            ensureAnimating()
        } else {
            animating = false
            removeCallbacks(frame)
        }
        invalidate()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (active) ensureAnimating()
    }

    override fun onDetachedFromWindow() {
        animating = false
        removeCallbacks(frame)
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (!active) return

        val w = width.toFloat()
        val h = height.toFloat()
        val thickness = 22f * resources.displayMetrics.density

        // Trên / dưới
        paint.shader = LinearGradient(
            0f, 0f, 0f, thickness,
            intArrayOf(withAlpha(170), Color.TRANSPARENT),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, w, thickness, paint)
        paint.shader = LinearGradient(
            0f, h - thickness, 0f, h,
            intArrayOf(Color.TRANSPARENT, withAlpha(170)),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, h - thickness, w, h, paint)

        // Trái / phải
        paint.shader = LinearGradient(
            0f, 0f, thickness, 0f,
            intArrayOf(withAlpha(170), Color.TRANSPARENT),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, thickness, h, paint)
        paint.shader = LinearGradient(
            w - thickness, 0f, w, 0f,
            intArrayOf(Color.TRANSPARENT, withAlpha(170)),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(w - thickness, 0f, w, h, paint)
        paint.shader = null
    }

    private fun withAlpha(alpha: Int): Int =
        Color.argb(alpha, Color.red(accent), Color.green(accent), Color.blue(accent))

    private fun ensureAnimating() {
        if (!animating && isAttachedToWindow) {
            animating = true
            postOnAnimation(frame)
        }
    }

    companion object {
        fun colorFor(phase: VoicePhase): Int = when (phase) {
            VoicePhase.ERROR -> Color.rgb(244, 63, 94)
            VoicePhase.SPEAKING -> Color.rgb(244, 114, 182)
            else -> Color.rgb(129, 140, 248)
        }
    }
}
