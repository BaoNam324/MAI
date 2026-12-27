package com.mai.agent.overlay

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RuntimeShader
import android.graphics.Shader
import androidx.annotation.RequiresApi
import com.mai.agent.voice.VoicePhase
import kotlin.math.min
import kotlin.math.sin

/** Renderer chung cho quả cầu sóng âm: AGSL (API 33+) hoặc Canvas (API 26–32). */
interface OrbRenderer {
    fun draw(canvas: Canvas, width: Int, height: Int, energy: Float, phase: VoicePhase, timeNanos: Long)
}

enum class OrbRendererKind { AGSL, CANVAS }

/** Quyết định renderer thuần Kotlin, dễ unit test, không chạm Android. */
object OrbRendererPolicy {
    fun select(sdkInt: Int, isLowRam: Boolean): OrbRendererKind =
        if (sdkInt >= 33 && !isLowRam) OrbRendererKind.AGSL else OrbRendererKind.CANVAS
}

object OrbPalette {
    fun colorFor(phase: VoicePhase): Int = when (phase) {
        VoicePhase.LISTENING -> Color.rgb(56, 189, 248)
        VoicePhase.THINKING -> Color.rgb(129, 140, 248)
        VoicePhase.SPEAKING -> Color.rgb(244, 114, 182)
        VoicePhase.NEEDS_USER -> Color.rgb(245, 158, 11)
        VoicePhase.ERROR -> Color.rgb(244, 63, 94)
        VoicePhase.IDLE -> Color.rgb(56, 189, 248)
    }

    fun withAlpha(color: Int, alpha: Int): Int =
        Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))
}

/**
 * Fallback mượt cho Android 8–12: radial gradient + vòng sóng hài hòa,
 * không dùng blur toàn màn hình để giữ 60fps trên máy RAM 4GB.
 */
class CanvasOrbRenderer : OrbRenderer {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f
    }

    override fun draw(
        canvas: Canvas,
        width: Int,
        height: Int,
        energy: Float,
        phase: VoicePhase,
        timeNanos: Long,
    ) {
        val cx = width / 2f
        val cy = height / 2f
        val base = min(width, height) * 0.30f
        val t = timeNanos / 1_000_000_000f
        val breathe = 1f + 0.035f * sin(t * 1.7f)
        val radius = base * (1f + energy * 0.24f) * breathe
        val accent = OrbPalette.colorFor(phase)

        paint.shader = RadialGradient(
            cx,
            cy,
            radius * 1.75f,
            intArrayOf(
                OrbPalette.withAlpha(accent, 190),
                OrbPalette.withAlpha(accent, 85),
                Color.TRANSPARENT,
            ),
            floatArrayOf(0f, 0.52f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy, radius * 1.75f, paint)

        paint.shader = null
        paint.color = Color.argb(
            (120 + energy * 80).toInt().coerceIn(0, 255),
            Color.red(accent),
            Color.green(accent),
            Color.blue(accent),
        )
        canvas.drawCircle(cx, cy, radius, paint)

        paint.color = Color.argb(
            (225 + energy * 30).toInt().coerceIn(0, 255),
            240,
            249,
            255,
        )
        canvas.drawCircle(cx, cy, radius * 0.34f, paint)

        ringPaint.color = OrbPalette.withAlpha(accent, 120 + (energy * 90).toInt())
        ringPaint.strokeWidth = 1.5f + energy * 1.8f
        canvas.drawCircle(cx, cy, radius * 1.12f, ringPaint)

        // Ba vòng sóng lan tỏa theo năng lượng giọng nói.
        repeat(3) { i ->
            val phaseOffset = (t * 0.65f + i * 0.33f) % 1f
            val waveRadius = radius * (1.18f + phaseOffset * 0.55f)
            ringPaint.color = OrbPalette.withAlpha(accent, (55f * (1f - phaseOffset)).toInt())
            ringPaint.strokeWidth = 1.2f
            canvas.drawCircle(cx, cy, waveRadius, ringPaint)
        }
    }
}

/**
 * AGSL RuntimeShader (Android 13+): quang phổ lỏng, biến dạng trực tiếp theo RMS.
 * Tham số uPhase dùng để chuyển màu không cần vẽ lại gradient Java-side.
 */
@RequiresApi(33)
class AgslOrbRenderer : OrbRenderer {
    private val shader = RuntimeShader(
        """
        uniform float uEnergy;
        uniform float uTime;
        uniform float uPhase;
        uniform vec2 uSize;

        half4 main(vec2 fragCoord) {
            vec2 p = (fragCoord - 0.5 * uSize) / uSize.y;
            float d = length(p);
            float wave = 0.5 + 0.5 * sin(d * 11.0 - uTime * 2.3 + uEnergy * 5.0);
            float ring = 1.0 - smoothstep(0.58, 0.78 + uEnergy * 0.07, d);
            float core = 1.0 - smoothstep(0.0, 0.54, d);
            float halo = exp(-d * 3.2) * (0.16 + uEnergy * 0.55);

            vec3 cyan = vec3(0.22, 0.74, 0.97);
            vec3 violet = vec3(0.51, 0.55, 0.97);
            vec3 pink = vec3(0.96, 0.45, 0.71);
            vec3 amber = vec3(0.96, 0.62, 0.44);
            vec3 color = mix(cyan, violet, wave);
            if (uPhase > 2.5 && uPhase < 3.5) {
                color = mix(color, violet, 0.6);
            }
            if (uPhase > 3.5 && uPhase < 4.5) {
                color = mix(color, pink, 0.65);
            }
            if (uPhase > 4.5 && uPhase < 5.5) {
                color = mix(color, amber, 0.6);
            }
            if (uPhase > 5.5) {
                color = mix(color, vec3(0.96, 0.25, 0.37), 0.7);
            }

            float alpha = clamp(core * 0.78 + ring * 0.22 + halo, 0.0, 0.92);
            return half4(vec4(color, alpha));
        }
        """.trimIndent(),
    )
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = this@AgslOrbRenderer.shader
    }

    override fun draw(
        canvas: Canvas,
        width: Int,
        height: Int,
        energy: Float,
        phase: VoicePhase,
        timeNanos: Long,
    ) {
        // RuntimeShader (API 33+) dùng setFloatUniform, không có setUniform.
        // AGSL khai báo: uniform float uEnergy/uTime/uPhase và uniform vec2 uSize.
        shader.setFloatUniform("uEnergy", energy)
        shader.setFloatUniform("uTime", timeNanos / 1_000_000_000f)
        shader.setFloatUniform("uPhase", phase.ordinal.toFloat())
        shader.setFloatUniform("uSize", width.toFloat(), height.toFloat())
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
    }
}
