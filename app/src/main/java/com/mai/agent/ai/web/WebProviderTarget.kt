package com.mai.agent.ai.web

enum class WebProviderTarget(
    val id: String,
    val displayName: String,
    val homeUrl: String,
    val inputSelectors: List<String>,
    val sendSelectors: List<String>,
    val responseSelectors: List<String>,
) {
    GEMINI_WEB(
        id = "web_gemini",
        displayName = "Gemini Web (Tài khoản cá nhân)",
        homeUrl = "https://gemini.google.com/app",
        inputSelectors = listOf(
            "div[contenteditable='true'][role='textbox']",
            "rich-textarea div[contenteditable='true']",
            "textarea",
        ),
        sendSelectors = listOf(
            "button[aria-label*='Send']",
            "button[aria-label*='Gửi']",
            "button.send-button",
        ),
        responseSelectors = listOf(
            "model-response",
            "message-content",
            "[data-message-author-role='model']",
        ),
    ),
    CHATGPT_WEB(
        id = "web_chatgpt",
        displayName = "ChatGPT Web (Tài khoản cá nhân)",
        homeUrl = "https://chatgpt.com/",
        inputSelectors = listOf(
            "#prompt-textarea",
            "div[contenteditable='true'][role='textbox']",
            "textarea",
        ),
        sendSelectors = listOf(
            "button[data-testid='send-button']",
            "button[aria-label*='Send']",
            "button[aria-label*='Gửi']",
        ),
        responseSelectors = listOf(
            "[data-message-author-role='assistant']",
            "article",
        ),
    ),
}
