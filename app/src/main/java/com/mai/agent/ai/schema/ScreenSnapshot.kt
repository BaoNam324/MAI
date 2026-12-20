package com.mai.agent.ai.schema

import kotlinx.serialization.Serializable

@Serializable
data class UiNodeSummary(
    val id: Int,
    val role: String,
    val label: String,
    val x: Int,
    val y: Int,
    val clickable: Boolean = false,
    val editable: Boolean = false,
    val scrollable: Boolean = false,
    val selected: Boolean = false,
)

@Serializable
data class ScreenSnapshot(
    val packageName: String,
    val activityName: String? = null,
    val generation: Long,
    val keyboardOpen: Boolean = false,
    val nodes: List<UiNodeSummary> = emptyList(),
) {
    fun toCompactPrompt(): String = buildString {
        val scrollIds = nodes.filter { it.scrollable }.map { it.id }
        append("PKG: ").append(packageName)
        if (!activityName.isNullOrBlank()) {
            append(" | ACT: ").append(activityName)
        }
        append(" | GEN: ").append(generation)
        append(" | KB: ").append(keyboardOpen)
        if (scrollIds.isNotEmpty()) {
            append(" | SCROLL: ").append(scrollIds.joinToString(prefix = "[", postfix = "]"))
        }
        append('\n')
        for (node in nodes) {
            append('[').append(node.id).append("] ")
            append(node.role)
            if (node.label.isNotBlank()) {
                append(" \"").append(node.label.replace("\"", "'")).append('"')
            }
            append(" (").append(node.x).append(',').append(node.y).append(')')
            if (node.editable) append(" [edit]")
            if (node.selected) append(" [selected]")
            append('\n')
        }
    }.trimEnd()
}
