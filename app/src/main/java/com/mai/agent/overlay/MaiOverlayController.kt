package com.mai.agent.overlay

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import com.mai.agent.engine.AgentLoopCoordinator
import com.mai.agent.engine.AgentRunUiState
import com.mai.agent.engine.accessibility.AgentAccessibilityService
import com.mai.agent.engine.safety.PendingConfirmation
import com.mai.agent.engine.safety.SafetyGuardrail
import com.mai.agent.voice.VoicePhase
import com.mai.agent.voice.VoicePreferences
import com.mai.agent.voice.VoiceSessionController
import com.mai.agent.voice.VoiceUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Điều phối các cửa sổ overlay của MAI:
 * 1) Quả cầu nổi kéo được (AGSL/Canvas) — chạm để nói, giữ để nhập lệnh chữ.
 * 2) Viền phát sáng khi AI đang tự điều khiển.
 * 3) Thẻ trạng thái + nút Dừng khẩn cấp 1 chạm.
 * 4) Thanh nhập lệnh kính mờ (chỉ hiện khi cần).
 *
 * Tất cả dùng TYPE_ACCESSIBILITY_OVERLAY của chính AccessibilityService,
 * không xin thêm quyền SYSTEM_ALERT_WINDOW và không giữ View trong StateFlow.
 */
class MaiOverlayController(
    private val context: Context,
    private val voice: VoiceSessionController,
    private val coordinator: AgentLoopCoordinator,
    private val prefs: VoicePreferences,
    private val guardrail: SafetyGuardrail? = (context as? AgentAccessibilityService)?.safetyGuardrail,
) {
    private val windowManager =
        context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var orb: OrbView? = null
    private var glow: EdgeGlowView? = null
    private var chip: StatusChipView? = null
    private var bar: CommandBarView? = null
    private var confirmation: ConfirmationView? = null

    private var started = false

    fun start() {
        if (started) return
        started = true
        addGlow()
        addChip()
        addOrb()
        reloadPreferences()
        scope.launch {
            combine(voice.uiState, coordinator.uiState) { v, a -> v to a }
                .collect { (voiceState, agentState) -> render(voiceState, agentState) }
        }
        // Hộp xác nhận phải nổi trên app đang được điều khiển, không chỉ trong app MAI.
        scope.launch {
            guardrail?.pendingConfirmation?.collect { showConfirmation(it) }
        }
    }

    fun stop() {
        if (!started) return
        started = false
        scope.cancel()
        removeView(glow)
        removeView(chip)
        removeView(bar)
        removeView(orb)
        removeView(confirmation)
        confirmation = null
        glow = null
        chip = null
        bar = null
        orb = null
    }

    private fun showConfirmation(pending: PendingConfirmation?) {
        removeView(confirmation)
        confirmation = null
        if (pending == null) return

        val view = ConfirmationView(
            context = context,
            pending = pending,
            onAllow = { guardrail?.resolveConfirmation(true) },
            onDeny = { guardrail?.resolveConfirmation(false) },
        )
        val params = WindowManager.LayoutParams(
            (screenWidth - dp(32)).coerceAtLeast(dp(240)),
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT,
        ).apply { gravity = Gravity.CENTER }
        if (addViewSafely(view, params)) {
            confirmation = view
            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        }
    }

    fun reloadPreferences() {
        val settings = prefs.get()
        orb?.visibility = if (settings.voiceEnabled && settings.showOrb) View.VISIBLE else View.GONE
    }

    fun showCommandBar(prefill: String) {
        // Tránh nghe song song với bàn phím: đóng phiên mic nhưng giữ text đã nghe.
        voice.stopSession()
        if (bar == null) {
            val view = CommandBarView(
                context = context,
                onSend = { text ->
                    hideCommandBar()
                    voice.submitTextCommand(text)
                },
                onClose = { hideCommandBar() },
            )
            bar = view
            val params = WindowManager.LayoutParams(
                (screenWidth - dp(24)).coerceAtLeast(dp(220)),
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT,
            ).apply {
                gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                y = dp(24)
                softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or
                    WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE
            }
            val added = addViewSafely(view, params)
            if (!added) {
                bar = null
                return
            }
        }
        bar?.prefill(prefill)
        bar?.visibility = View.VISIBLE
        bar?.alpha = 0.92f
        bar?.scaleX = 0.94f
        bar?.scaleY = 0.94f
        bar?.animate()
            ?.alpha(1f)
            ?.scaleX(1f)
            ?.scaleY(1f)
            ?.setDuration(220L)
            ?.setInterpolator(DecelerateInterpolator())
            ?.start()
        bar?.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        bar?.focusAndShowKeyboard()
    }

    fun hideCommandBar() {
        bar?.hideKeyboard()
        bar?.visibility = View.GONE
    }

    private fun addOrb() {
        val view = OrbView(
            context = context,
            onTap = {
                if (prefs.get().voiceEnabled) voice.toggleByOrbTap()
            },
            onLongPress = {
                showCommandBar(voice.uiState.value.partialText)
            },
        )
        val size = dp(112)
        val params = WindowManager.LayoutParams(
            size,
            size,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(12)
            y = (screenHeight / 4).coerceAtLeast(dp(120))
        }
        orb = view
        view.attachWindowManager(windowManager, params)
        addViewSafely(view, params)
    }

    private fun addGlow() {
        val view = EdgeGlowView(context)
        view.visibility = View.GONE
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        )
        glow = view
        addViewSafely(view, params)
    }

    private fun addChip() {
        val view = StatusChipView(context) { voice.emergencyStopAll() }
        view.visibility = View.GONE
        val params = WindowManager.LayoutParams(
            (screenWidth - dp(32)).coerceAtLeast(dp(240)),
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(48)
        }
        chip = view
        addViewSafely(view, params)
    }

    private fun render(voiceState: VoiceUiState, agentState: AgentRunUiState) {
        val engineWorking = agentState is AgentRunUiState.Working
        val visible = voiceState.isActive || engineWorking

        orb?.visibility = if (prefs.get().voiceEnabled && prefs.get().showOrb) {
            View.VISIBLE
        } else {
            View.GONE
        }
        orb?.setPhase(
            if (voiceState.phase == VoicePhase.IDLE && engineWorking) {
                VoicePhase.THINKING
            } else {
                voiceState.phase
            },
        )
        orb?.setRms(voiceState.rms)

        val glowActive = engineWorking || voiceState.phase == VoicePhase.THINKING
        glow?.setActive(
            glowActive,
            EdgeGlowView.colorFor(voiceState.phase),
        )

        chip?.visibility = if (visible) View.VISIBLE else View.GONE
        if (visible) {
            val (text, color) = statusFor(voiceState, agentState)
            chip?.update(text, color)
        }
    }

    private fun statusFor(
        voiceState: VoiceUiState,
        agentState: AgentRunUiState,
    ): Pair<String, Int> = when {
        agentState is AgentRunUiState.Working ->
            "Đang thực thi: ${agentState.statusText}" to Color.rgb(129, 140, 248)

        voiceState.phase == VoicePhase.LISTENING ->
            "Đang nghe — chạm quả cầu để dừng" to Color.rgb(56, 189, 248)

        voiceState.phase == VoicePhase.SPEAKING ->
            "MAI đang nói — chạm để ngắt lời" to Color.rgb(244, 114, 182)

        voiceState.phase == VoicePhase.THINKING ->
            "MAI đang suy nghĩ..." to Color.rgb(129, 140, 248)

        voiceState.phase == VoicePhase.NEEDS_USER ->
            voiceState.statusText to Color.rgb(245, 158, 11)

        voiceState.phase == VoicePhase.ERROR ->
            voiceState.statusText to Color.rgb(244, 63, 94)

        else -> "" to Color.WHITE
    }

    private fun addViewSafely(view: View, params: WindowManager.LayoutParams): Boolean {
        val result = runCatching { windowManager.addView(view, params) }
        if (result.isFailure) view.visibility = View.GONE
        return result.isSuccess
    }

    private fun removeView(view: View?) {
        if (view == null) return
        runCatching { windowManager.removeView(view) }
    }

    private val screenWidth: Int
        get() = context.resources.displayMetrics.widthPixels

    private val screenHeight: Int
        get() = context.resources.displayMetrics.heightPixels

    private fun dp(value: Int): Int =
        (value * context.resources.displayMetrics.density).toInt()
}
