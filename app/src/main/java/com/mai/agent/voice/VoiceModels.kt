package com.mai.agent.voice

/** Các pha của một lượt hội thoại giọng nói với MAI. */
enum class VoicePhase {
    IDLE,
    LISTENING,
    THINKING,
    SPEAKING,
    NEEDS_USER,
    ERROR,
}

/**
 * Trạng thái giao diện điều khiển quả cầu sóng âm, viền phát sáng và thẻ trạng thái.
 * Được quan sát bởi overlay, không bao giờ giữ tham chiếu View.
 */
data class VoiceUiState(
    val phase: VoicePhase = VoicePhase.IDLE,
    val partialText: String = "",
    val statusText: String = DEFAULT_STATUS,
    val rms: Float = 0f,
    val lastReply: String = "",
) {
    val isActive: Boolean get() = phase != VoicePhase.IDLE

    companion object {
        const val DEFAULT_STATUS = "Chạm quả cầu để nói chuyện với MAI"
    }
}

/**
 * Low-pass filter cho RMS: biến đỉnh âm thanh thành sóng mềm, đều,
 * tránh giật hình khi RMS thay đổi đột ngột.
 */
class RmsSmoother(
    private val alpha: Float = 0.35f,
) {
    private var current = 0f

    fun smooth(target: Float): Float {
        val clamped = target.coerceIn(0f, 1f)
        current += (clamped - current) * alpha.coerceIn(0.01f, 1f)
        return current
    }

    fun reset() {
        current = 0f
    }
}

/** Chuẩn hóa RMS (dB) của RecognitionListener về khoảng 0..1 cho shader/Canvas. */
object RmsNormalizer {
    fun normalize(rawDb: Float): Float {
        if (rawDb.isNaN() || rawDb.isInfinite()) return 0f
        if (rawDb < 0f) {
            // Một số engine trả dB âm (ví dụ -2..0) hoặc 0..10.
            return ((rawDb + 10f) / 10f).coerceIn(0f, 1f)
        }
        return (rawDb / 10f).coerceIn(0f, 1f)
    }
}

/** Biến câu nói thô thành lệnh sạch, bỏ thức tỉnh (wake phrase) và dấu câu. */
object VoiceCommandNormalizer {
    private val wakePhrases = listOf(
        "mai ơi",
        "mai oi",
        "hey mai",
        "chào mai",
        "chao mai",
        "ơi mai",
        "ok mai",
    )

    private val onlyNoise = setOf(
        "mai", "ơi", "oi", "a", "à", "ừ", "um", "hừ", "được", "ok", "okay",
    )

    fun normalize(raw: String): String {
        var text = raw
            .replace('\u00A0', ' ')
            .replace(Regex("\\s+"), " ")
            .trim()
            .trim('"', '“', '”', '\'', '.', ',', '!', '?', '…', '-', '—', ':', ';')
            .trim()

        if (text.isEmpty()) return ""

        // Bỏ thức tỉnh ở đầu câu, có kiểm tra ranh giới để không cắt nhầm từ.
        val lower = text.lowercase()
        for (phrase in wakePhrases) {
            if (lower.startsWith(phrase)) {
                val rest = text.substring(phrase.length)
                val boundary = rest.isEmpty() ||
                    rest.first().isWhitespace() ||
                    rest.first() in ".,!?-—:"
                if (boundary) {
                    text = rest.trimStart(' ', ',', '.', '!', '?', '-', '—', ':')
                    break
                }
            }
        }

        val normalized = text
            .replace(Regex("\\s+"), " ")
            .trim()
            .trim('"', '“', '”', '\'', '.', ',', '!', '?', '…', '-', '—', ':', ';')
            .trim()

        if (normalized.lowercase() in onlyNoise) return ""
        return normalized
    }
}
