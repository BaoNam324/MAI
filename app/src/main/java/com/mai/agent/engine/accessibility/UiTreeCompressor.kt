package com.mai.agent.engine.accessibility

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import com.mai.agent.ai.schema.ScreenSnapshot
import com.mai.agent.ai.schema.UiNodeSummary
import java.util.concurrent.atomic.AtomicLong

data class NodeRef(
    val id: Int,
    val nodeInfo: AccessibilityNodeInfo,
    val bounds: Rect,
    val centerXNorm: Int,
    val centerYNorm: Int,
    val role: String,
    val label: String,
)

data class CompressedTreeSnapshot(
    val snapshot: ScreenSnapshot,
    val nodeRefs: Map<Int, NodeRef>,
)

/**
 * Compresses the live Android AccessibilityNodeInfo hierarchy into a compact
 * [1..N] indexed snapshot (~150-250 tokens) in <50ms, filtering out MAI's own
 * overlay windows and empty layout containers.
 */
class UiTreeCompressor(
    private val maxNodes: Int = 60,
) {
    private val generationCounter = AtomicLong(0L)

    fun compress(
        rootNode: AccessibilityNodeInfo?,
        screenWidthPx: Int,
        screenHeightPx: Int,
        ownPackageName: String,
        activityName: String? = null,
        keyboardOpen: Boolean = false,
    ): CompressedTreeSnapshot {
        val gen = generationCounter.incrementAndGet()
        if (rootNode == null) {
            return CompressedTreeSnapshot(
                snapshot = ScreenSnapshot(
                    packageName = "unknown",
                    activityName = activityName,
                    generation = gen,
                    keyboardOpen = keyboardOpen,
                    nodes = emptyList(),
                ),
                nodeRefs = emptyMap(),
            )
        }

        val pkg = rootNode.packageName?.toString().orEmpty().ifBlank { "unknown" }
        if (pkg == ownPackageName) {
            return CompressedTreeSnapshot(
                snapshot = ScreenSnapshot(
                    packageName = pkg,
                    activityName = activityName,
                    generation = gen,
                    keyboardOpen = keyboardOpen,
                    nodes = emptyList(),
                ),
                nodeRefs = emptyMap(),
            )
        }

        val summaries = ArrayList<UiNodeSummary>(maxNodes)
        val refs = LinkedHashMap<Int, NodeRef>(maxNodes)
        val safeW = screenWidthPx.coerceAtLeast(1)
        val safeH = screenHeightPx.coerceAtLeast(1)

        traverse(
            node = rootNode,
            screenWidthPx = safeW,
            screenHeightPx = safeH,
            summaries = summaries,
            refs = refs,
        )

        return CompressedTreeSnapshot(
            snapshot = ScreenSnapshot(
                packageName = pkg,
                activityName = activityName,
                generation = gen,
                keyboardOpen = keyboardOpen,
                nodes = summaries,
            ),
            nodeRefs = refs,
        )
    }

    private fun traverse(
        node: AccessibilityNodeInfo,
        screenWidthPx: Int,
        screenHeightPx: Int,
        summaries: MutableList<UiNodeSummary>,
        refs: MutableMap<Int, NodeRef>,
    ) {
        if (summaries.size >= maxNodes) return
        if (!node.isVisibleToUser) return

        val label = extractLabel(node)
        val interactive = node.isClickable || node.isEditable || node.isScrollable || node.isCheckable
        val bounds = Rect()
        node.getBoundsInScreen(bounds)
        val hasArea = bounds.width() > 4 && bounds.height() > 4

        if (hasArea && (interactive || (label.isNotBlank() && node.childCount == 0))) {
            val id = summaries.size + 1
            val cxNorm = normalizeCoord(bounds.centerX(), screenWidthPx)
            val cyNorm = normalizeCoord(bounds.centerY(), screenHeightPx)
            val role = inferShortRole(
                className = node.className?.toString().orEmpty(),
                editable = node.isEditable,
                clickable = node.isClickable,
                scrollable = node.isScrollable,
            )

            summaries.add(
                UiNodeSummary(
                    id = id,
                    role = role,
                    label = label.take(64),
                    x = cxNorm,
                    y = cyNorm,
                    clickable = node.isClickable,
                    editable = node.isEditable,
                    scrollable = node.isScrollable,
                    selected = node.isSelected || node.isChecked,
                ),
            )
            refs[id] = NodeRef(
                id = id,
                nodeInfo = node,
                bounds = bounds,
                centerXNorm = cxNorm,
                centerYNorm = cyNorm,
                role = role,
                label = label,
            )
        }

        val count = node.childCount
        for (i in 0 until count) {
            if (summaries.size >= maxNodes) break
            val child = node.getChild(i) ?: continue
            traverse(child, screenWidthPx, screenHeightPx, summaries, refs)
        }
    }

    private fun extractLabel(node: AccessibilityNodeInfo): String {
        val text = node.text?.toString()?.trim().orEmpty()
        if (text.isNotBlank()) return text
        val desc = node.contentDescription?.toString()?.trim().orEmpty()
        if (desc.isNotBlank()) return desc
        val hint = node.hintText?.toString()?.trim().orEmpty()
        if (hint.isNotBlank()) return hint
        return ""
    }

    companion object {
        fun normalizeCoord(px: Int, maxPx: Int): Int {
            if (maxPx <= 0) return 0
            return ((px.toFloat() / maxPx.toFloat()) * 1000f)
                .toInt()
                .coerceIn(0, 1000)
        }

        fun inferShortRole(
            className: String,
            editable: Boolean,
            clickable: Boolean,
            scrollable: Boolean,
        ): String {
            if (editable) return "edit"
            val lower = className.lowercase()
            return when {
                lower.contains("edittext") -> "edit"
                lower.contains("button") -> "btn"
                lower.contains("checkbox") || lower.contains("switch") -> "toggle"
                lower.contains("tab") -> "tab"
                lower.contains("recyclerview") || lower.contains("scrollview") || lower.contains("listview") -> "list"
                lower.contains("imageview") || lower.contains("image") -> if (clickable) "icon" else "img"
                scrollable -> "list"
                clickable -> "btn"
                else -> "txt"
            }
        }
    }
}
