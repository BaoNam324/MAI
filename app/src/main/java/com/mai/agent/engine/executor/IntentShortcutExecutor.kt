package com.mai.agent.engine.executor

import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.provider.AlarmClock
import android.provider.Settings
import android.view.KeyEvent
import com.mai.agent.ai.schema.IntentAction
import com.mai.agent.ai.schema.SystemControlAction

/**
 * Priority 2 Executor (~100ms): Bypasses UI navigation via Android Intents, Deep Links,
 * AudioManager, and CameraManager.
 */
class IntentShortcutExecutor(
    private val context: Context,
) {
    private var torchEnabled = false

    fun executeIntent(action: IntentAction): Boolean {
        val target = action.target?.trim().orEmpty()
        return when (action.action.lowercase()) {
            "open_app" -> launchApp(target)
            "open_url" -> startSafely(Intent(Intent.ACTION_VIEW, Uri.parse(ensureScheme(target))))
            "youtube_search" -> {
                val encoded = Uri.encode(target)
                val ytIntent = Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("https://www.youtube.com/results?search_query=$encoded"),
                )
                startSafely(ytIntent)
            }
            "maps_nav" -> {
                val encoded = Uri.encode(target)
                val nav = Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=$encoded"))
                startSafely(nav) || startSafely(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=$encoded")))
            }
            "alarm" -> {
                val hour = action.extras["hour"]?.toIntOrNull() ?: 7
                val minute = action.extras["minute"]?.toIntOrNull() ?: 0
                val alarm = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                    putExtra(AlarmClock.EXTRA_HOUR, hour)
                    putExtra(AlarmClock.EXTRA_MINUTES, minute)
                    if (target.isNotBlank()) putExtra(AlarmClock.EXTRA_MESSAGE, target)
                    putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                }
                startSafely(alarm)
            }
            "dial" -> startSafely(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$target")))
            "sms" -> {
                val sms = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$target")).apply {
                    action.extras["body"]?.let { putExtra("sms_body", it) }
                }
                startSafely(sms)
            }
            "settings" -> openSettingsPage(target)
            else -> false
        }
    }

    fun executeSystemControl(action: SystemControlAction): Boolean {
        val cmd = action.cmd.lowercase()
        val value = action.value?.trim()?.lowercase().orEmpty()
        return when (cmd) {
            "volume" -> controlVolume(value)
            "media_toggle" -> dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
            "media_next" -> dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT)
            "media_prev" -> dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS)
            "flashlight" -> controlFlashlight(value)
            else -> false
        }
    }

    private fun launchApp(query: String): Boolean {
        if (query.isBlank()) return false
        val pm = context.packageManager

        // Direct package match first
        pm.getLaunchIntentForPackage(query)?.let { return startSafely(it) }

        // Fuzzy match by installed app label
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = pm.queryIntentActivities(launcherIntent, 0)
        val lowerQuery = query.lowercase()
        val labelled = apps.map { it to it.loadLabel(pm)?.toString()?.lowercase().orEmpty() }
        // Ưu tiên khớp chính xác để "zalo" không mở nhầm "ZaloPay".
        val match = (
            labelled.firstOrNull { it.second == lowerQuery }
                ?: labelled.firstOrNull { it.second.startsWith("$lowerQuery ") }
                ?: labelled.firstOrNull { it.second.contains(lowerQuery) }
            )?.first ?: return false

        val launch = pm.getLaunchIntentForPackage(match.activityInfo.packageName) ?: return false
        return startSafely(launch)
    }

    private fun openSettingsPage(target: String): Boolean {
        val settingsAction = when (target.lowercase()) {
            "wifi", "wi-fi" -> Settings.ACTION_WIFI_SETTINGS
            "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS
            "accessibility" -> Settings.ACTION_ACCESSIBILITY_SETTINGS
            "display" -> Settings.ACTION_DISPLAY_SETTINGS
            "sound" -> Settings.ACTION_SOUND_SETTINGS
            "battery" -> Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS
            else -> Settings.ACTION_SETTINGS
        }
        return startSafely(Intent(settingsAction))
    }

    private fun controlVolume(value: String): Boolean {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
        val stream = AudioManager.STREAM_MUSIC
        when (value) {
            "up" -> audio.adjustStreamVolume(stream, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
            "down" -> audio.adjustStreamVolume(stream, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
            "mute" -> audio.setStreamVolume(stream, 0, AudioManager.FLAG_SHOW_UI)
            else -> {
                val pct = value.toIntOrNull()?.coerceIn(0, 100) ?: return false
                val max = audio.getStreamMaxVolume(stream)
                audio.setStreamVolume(stream, (max * pct) / 100, AudioManager.FLAG_SHOW_UI)
            }
        }
        return true
    }

    private fun dispatchMediaKey(keyCode: Int): Boolean {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
        return true
    }

    private fun controlFlashlight(value: String): Boolean {
        val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return false
        val cameraId = cameraManager.cameraIdList.firstOrNull { id ->
            val chars = cameraManager.getCameraCharacteristics(id)
            chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        } ?: return false

        val nextState = when (value) {
            "on", "true", "1" -> true
            "off", "false", "0" -> false
            else -> !torchEnabled
        }
        return runCatching {
            cameraManager.setTorchMode(cameraId, nextState)
            torchEnabled = nextState
            true
        }.getOrDefault(false)
    }

    private fun ensureScheme(url: String): String {
        if (url.startsWith("http://") || url.startsWith("https://") || url.contains("://")) return url
        return "https://$url"
    }

    private fun startSafely(intent: Intent): Boolean {
        return runCatching {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }
}
