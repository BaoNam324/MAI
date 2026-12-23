package com.mai.agent.overlay

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.ImageButton
import android.widget.LinearLayout

/**
 * Thanh nhập lệnh nổi kính mờ, dùng khi người dùng nhấn giữ quả cầu.
 * Chỉ hiện khi cần; không chiếm vĩnh viễn màn hình.
 */
class CommandBarView(
    context: Context,
    private val onSend: (String) -> Unit,
    private val onClose: () -> Unit,
) : LinearLayout(context) {

    private val editText = EditText(context).apply {
        setTextSize(15f)
        setTextColor(Color.WHITE)
        setHintTextColor(Color.argb(160, 226, 232, 240))
        hint = "Nhập lệnh cho MAI..."
        setSingleLine(true)
        inputType = InputType.TYPE_CLASS_TEXT
        imeOptions = EditorInfo.IME_ACTION_SEND
        setBackgroundColor(Color.TRANSPARENT)
        setPadding(dp(14), dp(10), dp(6), dp(10))
        typeface = Typeface.DEFAULT
        importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
        setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEND) {
                submit()
                true
            } else {
                false
            }
        }
    }

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(6), dp(6), dp(4), dp(6))
        background = GradientDrawable().apply {
            cornerRadius = dp(22).toFloat()
            setColor(Color.argb(236, 20, 25, 35))
            setStroke(dp(1), Color.argb(90, 56, 189, 248))
        }

        addView(editText, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))

        val sendButton = ImageButton(context).apply {
            setImageResource(android.R.drawable.ic_menu_send)
            setBackgroundColor(Color.TRANSPARENT)
            contentDescription = "Gửi lệnh"
            setColorFilter(Color.rgb(56, 189, 248))
            setPadding(dp(12), dp(12), dp(12), dp(12))
            setOnClickListener { submit() }
        }
        addView(sendButton, LayoutParams(dp(48), dp(48)))

        val closeButton = ImageButton(context).apply {
            setImageResource(android.R.drawable.ic_menu_close_clear_cancel)
            setBackgroundColor(Color.TRANSPARENT)
            contentDescription = "Đóng thanh lệnh"
            setColorFilter(Color.argb(190, 226, 232, 240))
            setPadding(dp(10), dp(10), dp(10), dp(10))
            setOnClickListener { onClose() }
        }
        addView(closeButton, LayoutParams(dp(44), dp(48)))
    }

    fun prefill(text: String) {
        editText.setText(text)
        editText.setSelection(editText.text?.length ?: 0)
    }

    fun focusAndShowKeyboard() {
        editText.requestFocus()
        editText.post {
            val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.showSoftInput(editText, InputMethodManager.SHOW_IMPLICIT)
        }
    }

    fun hideKeyboard() {
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.hideSoftInputFromWindow(editText.windowToken, 0)
        editText.clearFocus()
    }

    fun currentText(): String = editText.text?.toString().orEmpty()

    private fun submit() {
        val text = currentText().trim()
        if (text.isEmpty()) return
        editText.setText("")
        onSend(text)
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()
}
