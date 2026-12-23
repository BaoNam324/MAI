package com.mai.agent.overlay

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Thẻ trạng thái nổi + nút Dừng khẩn cấp 1 chạm.
 * Nền kính mờ nhẹ (alpha 0.9) + viền hairline, không blur toàn màn hình.
 */
class StatusChipView(
    context: Context,
    onStop: () -> Unit,
) : LinearLayout(context) {

    private val statusText = TextView(context).apply {
        textSize = 13f
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(Color.WHITE)
        maxLines = 2
        ellipsize = android.text.TextUtils.TruncateAt.END
    }

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(16), dp(4), dp(6), dp(4))
        background = GradientDrawable().apply {
            cornerRadius = dp(28).toFloat()
            setColor(Color.argb(238, 20, 25, 35))
            setStroke(dp(1), Color.argb(70, 56, 189, 248))
        }

        addView(statusText, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))

        val stopButton = ImageButton(context).apply {
            setImageResource(android.R.drawable.ic_menu_close_clear_cancel)
            setBackgroundColor(Color.TRANSPARENT)
            contentDescription = "Dừng khẩn cấp"
            setColorFilter(Color.rgb(244, 63, 94))
            setPadding(dp(10), dp(10), dp(10), dp(10))
            setOnClickListener { onStop() }
        }
        addView(stopButton, LayoutParams(dp(48), dp(48)))
    }

    fun update(text: String, accentColor: Int = Color.WHITE) {
        statusText.text = text
        statusText.setTextColor(accentColor)
        contentDescription = text
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()
}
