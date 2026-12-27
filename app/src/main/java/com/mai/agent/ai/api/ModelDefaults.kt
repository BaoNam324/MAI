package com.mai.agent.ai.api

/**
 * Model mặc định và các model đã bị nhà cung cấp tắt / giới hạn (rà soát 12/2026).
 * Model cũ được tự chuyển sang mặc định thay vì để người dùng nhận lỗi 404.
 */
object ModelDefaults {
    const val GEMINI = "gemini-3.8-flash"
    const val OPENAI = "gpt-6-luna"
    const val CLAUDE = "claude-sonnet-5-6"

    private val retiredClaude = setOf(
        "claude-sonnet-4-20250514",
        "claude-sonnet-4-0",
        "claude-sonnet-4-5",
        "claude-sonnet-4-5-20250929",
        "claude-opus-4-20250514",
        "claude-opus-4-0",
        "claude-opus-4-1",
        "claude-opus-4-1-20250805",
    )

    fun gemini(model: String): String {
        val id = model.trim()
        val retired = id.startsWith("gemini-1.") || id.startsWith("gemini-2.0-") || id == "gemini-2.5-flash"
        return if (id.isEmpty() || retired) GEMINI else id
    }

    fun claude(model: String): String {
        val id = model.trim()
        return if (id.isEmpty() || id.startsWith("claude-3") || id in retiredClaude) CLAUDE else id
    }

    /** Chỉ đổi model cũ khi gọi thẳng OpenAI; máy chủ tương thích khác giữ nguyên tên model. */
    fun openAi(model: String, baseUrl: String): String {
        val id = model.trim()
        val retired = isOpenAiHost(baseUrl) && id.startsWith("gpt-4o-mini")
        return if (id.isEmpty() || retired) OPENAI else id
    }

    fun isOpenAiHost(baseUrl: String): Boolean = baseUrl.contains("api.openai.com", ignoreCase = true)
}
