package com.mai.agent.ai.schema

/**
 * Stateful streaming JSON extractor supporting Early Stream Abort:
 * emits the first balanced JSON object `{ ... }` as soon as it closes
 * so the Android engine can execute immediately without waiting for trailing tokens.
 */
class StreamJsonParser {
    private val buffer = StringBuilder()
    private var started = false
    private var depth = 0
    private var inString = false
    private var escaped = false
    private var completedJson: String? = null

    fun feed(chunk: String): String? {
        if (completedJson != null) return completedJson

        for (ch in chunk) {
            if (!started) {
                if (ch == '{') {
                    started = true
                    depth = 1
                    buffer.append(ch)
                }
                continue
            }

            buffer.append(ch)

            if (inString) {
                if (escaped) {
                    escaped = false
                } else if (ch == '\\') {
                    escaped = true
                } else if (ch == '"') {
                    inString = false
                }
                continue
            }

            when (ch) {
                '"' -> inString = true
                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) {
                        completedJson = buffer.toString()
                        return completedJson
                    }
                }
            }
        }
        return null
    }

    fun feedAndDecode(chunk: String): ActionEnvelope? {
        val raw = feed(chunk) ?: return null
        return MaiJson.decodeFromString(ActionEnvelope.serializer(), raw)
    }

    fun reset() {
        buffer.clear()
        started = false
        depth = 0
        inString = false
        escaped = false
        completedJson = null
    }
}
