package com.mai.agent.engine.accessibility

import android.accessibilityservice.AccessibilityService
import android.os.Build
import android.util.DisplayMetrics
import android.view.KeyEvent
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import com.mai.agent.engine.executor.ActionBatchExecutor
import com.mai.agent.engine.executor.DirectNodeExecutor
import com.mai.agent.engine.executor.GestureFallbackExecutor
import com.mai.agent.engine.executor.IntentShortcutExecutor
import com.mai.agent.engine.safety.SafetyGuardrail
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * MAI Zero-ADB Accessibility Engine Service.
 * Connects UI tree compression, event-driven waiting, direct semantic execution,
 * hardware key triggers, and SafetyGuardrail emergency stop.
 */
class AgentAccessibilityService : AccessibilityService() {

    private val compressor = UiTreeCompressor()
    private val eventWaiter = EventDrivenWaiter()
    val safetyGuardrail = SafetyGuardrail()

    lateinit var batchExecutor: ActionBatchExecutor
        private set

    @Volatile
    private var lastActivityName: String? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        batchExecutor = ActionBatchExecutor(
            service = this,
            directNodeExecutor = DirectNodeExecutor(this),
            intentShortcutExecutor = IntentShortcutExecutor(this),
            gestureFallbackExecutor = GestureFallbackExecutor(this, ::currentScreenSize),
            eventDrivenWaiter = eventWaiter,
            safetyGuardrail = safetyGuardrail,
        )
        _activeInstance = this
        _isConnected.value = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        when (event.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                event.className?.toString()?.let { cls ->
                    if (cls.contains(".")) lastActivityName = cls.substringAfterLast('.')
                }
                eventWaiter.notifyEvent(UiEventKind.WINDOW_STATE_CHANGED)
            }
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED -> {
                eventWaiter.notifyEvent(UiEventKind.WINDOW_CONTENT_CHANGED)
            }
        }
    }

    override fun onKeyEvent(event: KeyEvent?): Boolean {
        if (event == null) return false
        // Instant hardware cancel when MAI is actively executing
        if (event.action == KeyEvent.ACTION_DOWN &&
            (event.keyCode == KeyEvent.KEYCODE_VOLUME_UP || event.keyCode == KeyEvent.KEYCODE_POWER) &&
            !safetyGuardrail.isStopped()
        ) {
            val running = batchExecutor.state.value is com.mai.agent.engine.executor.EngineExecutionState.Running
            if (running) {
                safetyGuardrail.triggerEmergencyStop()
                return true
            }
        }
        return super.onKeyEvent(event)
    }

    override fun onInterrupt() {
        safetyGuardrail.triggerEmergencyStop()
    }

    override fun onDestroy() {
        if (_activeInstance === this) _activeInstance = null
        _isConnected.value = false
        super.onDestroy()
    }

    fun captureCompressedTree(): CompressedTreeSnapshot {
        val (w, h) = currentScreenSize()
        val targetRoot = findForegroundNonMaiRoot()
        return compressor.compress(
            rootNode = targetRoot,
            screenWidthPx = w,
            screenHeightPx = h,
            ownPackageName = packageName,
            activityName = lastActivityName,
        )
    }

    private fun findForegroundNonMaiRoot() =
        windows.asReversed()
            .mapNotNull { it.root }
            .firstOrNull { root ->
                val pkg = root.packageName?.toString().orEmpty()
                pkg.isNotBlank() && pkg != packageName && pkg != "com.android.systemui"
            } ?: rootInActiveWindow

    private fun currentScreenSize(): Pair<Int, Int> {
        val wm = getSystemService(WINDOW_SERVICE) as? WindowManager ?: return 1080 to 2400
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = wm.currentWindowMetrics.bounds
            bounds.width() to bounds.height()
        } else {
            @Suppress("DEPRECATION")
            val dm = DisplayMetrics()
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealMetrics(dm)
            dm.widthPixels to dm.heightPixels
        }
    }

    companion object {
        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        @Volatile
        private var _activeInstance: AgentAccessibilityService? = null

        fun current(): AgentAccessibilityService? = _activeInstance
    }
}
