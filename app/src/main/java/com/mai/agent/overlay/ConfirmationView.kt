package com.mai.agent.overlay

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.mai.agent.engine.safety.PendingConfirmation

/**
 * Hộp xác nhận thao tác nhạy cảm, nổi trên app MAI đang điều khiển.
 * Không trả lời thì SafetyGuardrail tự từ chối khi hết thời hạn.
 */
class ConfirmationView(
    context: Context,
    pending: PendingConfirmation,
    onAllow: () -> Unit,
    onDeny: () -> Unit,
) : LinearLayout(context) {

    init {
        orientation = VERTICAL
        setPadding(dp(18), dp(16), dp(18), dp(8))
        background = GradientDrawable().apply {
            cornerRadius = dp(22).toFloat()
            setColor(Color.argb(250, 20, 25, 35))
            setStroke(dp(1), Color.rgb(245, 158, 11))
        }

        addView(line(pending.title, 16f, Color.rgb(245, 158, 11), bold = true))
        addView(line(pending.reason, 14f, Color.WHITE))
        addView(line("Thao tác: ${pending.actionSummary}", 13f, Color.rgb(203, 213, 225)))

        val buttons = LinearLayout(context)
        buttons.orientation = HORIZONTAL
        buttons.gravity = Gravity.END
        buttons.addView(choice("Từ chối", Color.rgb(203, 213, 225), onDeny))
        buttons.addView(choice("Cho phép", Color.rgb(56, 189, 248), onAllow))
        addView(buttons)
    }

    private fun line(value: String, size: Float, color: Int, bold: Boolean = false): TextView {
        val view = TextView(context)
        view.text = value
        view.textSize = size
        view.setTextColor(color)
        view.setPadding(0, 0, 0, dp(8))
        if (bold) view.typeface = Typeface.DEFAULT_BOLD
        return view
    }

    private fun choice(value: String, color: Int, onClick: () -> Unit): Button {
        val button = Button(context)
        button.text = value
        button.isAllCaps = false
        button.setTextColor(color)
        button.setBackgroundColor(Color.TRANSPARENT)
        button.setOnClickListener { onClick() }
        return button
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()
}
