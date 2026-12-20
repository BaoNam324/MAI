package com.mai.agent.ai.schema

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@OptIn(ExperimentalSerializationApi::class)
val MaiJson: Json = Json {
    classDiscriminator = "type"
    ignoreUnknownKeys = true
    encodeDefaults = true
    isLenient = true
    explicitNulls = false
}

@Serializable
enum class EnvelopeStatus {
    @SerialName("continue") CONTINUE,
    @SerialName("done") DONE,
    @SerialName("ask_user") ASK_USER,
    @SerialName("need_vision") NEED_VISION,
    @SerialName("error") ERROR,
}

@Serializable
enum class RiskLevel {
    @SerialName("low") LOW,
    @SerialName("medium") MEDIUM,
    @SerialName("high") HIGH,
}

@Serializable
enum class WaitMode {
    @SerialName("auto") AUTO,
    @SerialName("window_change") WINDOW_CHANGE,
    @SerialName("none") NONE,
}

@Serializable
data class ActionEnvelope(
    val v: Int = 1,
    val gen: Long = 0L,
    val status: EnvelopeStatus = EnvelopeStatus.CONTINUE,
    val thought: String? = null,
    val speak: String? = null,
    val risk: RiskLevel = RiskLevel.LOW,
    val actions: List<AgentAction> = emptyList(),
)

@Serializable
sealed interface AgentAction {
    val wait: WaitMode
    val timeoutMs: Long
    val confirm: Boolean
    val fallback: AgentAction?
}

@Serializable
@SerialName("intent")
data class IntentAction(
    val action: String,
    val target: String? = null,
    val extras: Map<String, String> = emptyMap(),
    override val wait: WaitMode = WaitMode.WINDOW_CHANGE,
    @SerialName("timeout_ms") override val timeoutMs: Long = 2000L,
    override val confirm: Boolean = false,
    override val fallback: AgentAction? = null,
) : AgentAction

@Serializable
@SerialName("click_node")
data class ClickNodeAction(
    @SerialName("node_id") val nodeId: Int,
    @SerialName("long_click") val longClick: Boolean = false,
    override val wait: WaitMode = WaitMode.AUTO,
    @SerialName("timeout_ms") override val timeoutMs: Long = 2000L,
    override val confirm: Boolean = false,
    override val fallback: AgentAction? = null,
) : AgentAction

@Serializable
@SerialName("set_text")
data class SetTextAction(
    @SerialName("node_id") val nodeId: Int,
    val text: String,
    val clear: Boolean = true,
    val submit: Boolean = false,
    override val wait: WaitMode = WaitMode.AUTO,
    @SerialName("timeout_ms") override val timeoutMs: Long = 1500L,
    override val confirm: Boolean = false,
    override val fallback: AgentAction? = null,
) : AgentAction

@Serializable
@SerialName("scroll_node")
data class ScrollNodeAction(
    @SerialName("node_id") val nodeId: Int? = null,
    val dir: String = "down",
    @SerialName("to_text") val toText: String? = null,
    override val wait: WaitMode = WaitMode.AUTO,
    @SerialName("timeout_ms") override val timeoutMs: Long = 1500L,
    override val confirm: Boolean = false,
    override val fallback: AgentAction? = null,
) : AgentAction

@Serializable
@SerialName("tap_xy")
data class TapXyAction(
    val x: Int,
    val y: Int,
    @SerialName("duration_ms") val durationMs: Long = 25L,
    override val wait: WaitMode = WaitMode.AUTO,
    @SerialName("timeout_ms") override val timeoutMs: Long = 1800L,
    override val confirm: Boolean = false,
    override val fallback: AgentAction? = null,
) : AgentAction

@Serializable
@SerialName("swipe_xy")
data class SwipeXyAction(
    val x1: Int,
    val y1: Int,
    val x2: Int,
    val y2: Int,
    @SerialName("duration_ms") val durationMs: Long = 180L,
    override val wait: WaitMode = WaitMode.AUTO,
    @SerialName("timeout_ms") override val timeoutMs: Long = 1800L,
    override val confirm: Boolean = false,
    override val fallback: AgentAction? = null,
) : AgentAction

@Serializable
@SerialName("global_action")
data class GlobalAction(
    val name: String,
    override val wait: WaitMode = WaitMode.AUTO,
    @SerialName("timeout_ms") override val timeoutMs: Long = 1500L,
    override val confirm: Boolean = false,
    override val fallback: AgentAction? = null,
) : AgentAction

@Serializable
@SerialName("system_control")
data class SystemControlAction(
    val cmd: String,
    val value: String? = null,
    override val wait: WaitMode = WaitMode.NONE,
    @SerialName("timeout_ms") override val timeoutMs: Long = 1000L,
    override val confirm: Boolean = false,
    override val fallback: AgentAction? = null,
) : AgentAction

@Serializable
@SerialName("webhook")
data class WebhookAction(
    val url: String,
    val method: String = "POST",
    val headers: Map<String, String> = emptyMap(),
    val body: String? = null,
    override val wait: WaitMode = WaitMode.NONE,
    @SerialName("timeout_ms") override val timeoutMs: Long = 5000L,
    override val confirm: Boolean = true,
    override val fallback: AgentAction? = null,
) : AgentAction

@Serializable
@SerialName("done")
data class DoneAction(
    val summary: String,
    val data: Map<String, String> = emptyMap(),
    override val wait: WaitMode = WaitMode.NONE,
    @SerialName("timeout_ms") override val timeoutMs: Long = 0L,
    override val confirm: Boolean = false,
    override val fallback: AgentAction? = null,
) : AgentAction
