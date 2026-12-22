package com.mai.agent.voice

import android.content.Context
import android.content.SharedPreferences

/**
 * Cài đặt giọng nói & kích hoạt, giữ phẳng trong 1 sheet Cài đặt.
 * Mặc định an toàn: bật giọng nói, tự mở mic liên tục, hiện quả cầu,
 * giữ cách gọi bằng nút Giảm âm lượng (có thể tắt).
 */
data class SavedVoiceSettings(
    val voiceEnabled: Boolean = true,
    val continuousMode: Boolean = true,
    val speakReplies: Boolean = true,
    val showOrb: Boolean = true,
    val volumeDownTrigger: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val speechRate: Float = 1.0f,
    val preferVietnameseVoice: Boolean = true,
) {
    val isVoiceReady: Boolean
        get() = voiceEnabled
}

class VoicePreferences(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("mai_voice_prefs", Context.MODE_PRIVATE)

    @Volatile
    private var cached: SavedVoiceSettings = load()

    fun get(): SavedVoiceSettings = cached

    fun save(settings: SavedVoiceSettings) {
        cached = settings
        prefs.edit()
            .putBoolean("voice_enabled", settings.voiceEnabled)
            .putBoolean("continuous_mode", settings.continuousMode)
            .putBoolean("speak_replies", settings.speakReplies)
            .putBoolean("show_orb", settings.showOrb)
            .putBoolean("volume_down_trigger", settings.volumeDownTrigger)
            .putBoolean("haptics_enabled", settings.hapticsEnabled)
            .putFloat("speech_rate", settings.speechRate.coerceIn(0.6f, 1.6f))
            .putBoolean("prefer_vietnamese_voice", settings.preferVietnameseVoice)
            .apply()
    }

    fun reload() {
        cached = load()
    }

    private fun load(): SavedVoiceSettings = SavedVoiceSettings(
        voiceEnabled = prefs.getBoolean("voice_enabled", true),
        continuousMode = prefs.getBoolean("continuous_mode", true),
        speakReplies = prefs.getBoolean("speak_replies", true),
        showOrb = prefs.getBoolean("show_orb", true),
        volumeDownTrigger = prefs.getBoolean("volume_down_trigger", true),
        hapticsEnabled = prefs.getBoolean("haptics_enabled", true),
        speechRate = prefs.getFloat("speech_rate", 1.0f).coerceIn(0.6f, 1.6f),
        preferVietnameseVoice = prefs.getBoolean("prefer_vietnamese_voice", true),
    )
}
