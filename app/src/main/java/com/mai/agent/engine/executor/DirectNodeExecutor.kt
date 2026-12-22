package com.mai.agent.engine.executor

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo
import com.mai.agent.ai.schema.ClickNodeAction
import com.mai.agent.ai.schema.ScrollNodeAction
import com.mai.agent.ai.schema.SetTextAction
import com.mai.agent.engine.accessibility.NodeRef

/**
 * Priority 1 Executor (<5ms): Direct semantic AccessibilityNodeInfo execution
 * with Vietnamese Unicode ACTION_SET_TEXT and clipboard-paste fallback.
 */
class DirectNodeExecutor(
    private val context: Context,
) {
    fun click(action: ClickNodeAction, nodeRef: NodeRef?): Boolean {
        val node = nodeRef?.nodeInfo ?: return false
        node.refresh()
        val actionId = if (action.longClick) {
            AccessibilityNodeInfo.ACTION_LONG_CLICK
        } else {
            AccessibilityNodeInfo.ACTION_CLICK
        }
        if (node.performAction(actionId)) return true

        // Walk up one clickable parent if leaf text node was indexed
        var parent = node.parent
        var hops = 0
        while (parent != null && hops < 3) {
            if (parent.isClickable && parent.performAction(actionId)) {
                return true
            }
            parent = parent.parent
            hops++
        }
        return false
    }

    fun setText(action: SetTextAction, nodeRef: NodeRef?): Boolean {
        val node = nodeRef?.nodeInfo ?: return false
        node.refresh()
        node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)

        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, action.text)
        }
        var ok = node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)

        // Fallback for custom Flutter/ReactNative/WebView inputs: temporary Clipboard + PASTE
        if (!ok) {
            ok = pasteViaClipboard(node, action.text)
        }

        if (ok && action.submit && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            node.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
        }
        return ok
    }

    fun scroll(action: ScrollNodeAction, nodeRef: NodeRef?): Boolean {
        val node = nodeRef?.nodeInfo ?: return false
        node.refresh()
        val scrollAction = when (action.dir.lowercase()) {
            "up", "left", "backward" -> AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
            else -> AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
        }
        return node.performAction(scrollAction)
    }

    private fun pasteViaClipboard(node: AccessibilityNodeInfo, text: String): Boolean {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            ?: return false
        val previous = runCatching { clipboard.primaryClip }.getOrNull()
        return try {
            clipboard.setPrimaryClip(ClipData.newPlainText("mai_input", text))
            node.performAction(AccessibilityNodeInfo.ACTION_PASTE)
        } finally {
            if (previous != null) {
                runCatching { clipboard.setPrimaryClip(previous) }
            }
        }
    }
}
