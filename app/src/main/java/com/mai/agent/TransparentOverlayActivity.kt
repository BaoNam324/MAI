package com.mai.agent

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat

/**
 * Activity trong suốt để ghim vào Smart Sidebar / gọi từ Quick Settings Tile.
 * Chỉ tồn tại trong tích tắc: xin quyền micro nếu thiếu, gọi phiên giọng nói, rồi finish.
 *
 * Dùng Activity Result API (giống [MainActivity]) thay vì override
 * `onRequestPermissionsResult`: từ androidx.activity 1.9.3 chữ ký cũ
 * (`Array<out String>`, 3 tham số) không còn khớp nữa nên sẽ không biên dịch được.
 */
class TransparentOverlayActivity : ComponentActivity() {

    private val micPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        // Dù được cấp hay không vẫn kết thúc nhanh: VoiceSessionController sẽ tự
        // báo cho người dùng nếu micro chưa có quyền.
        if (granted) startVoiceSession() else finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (hasMicrophone()) {
            startVoiceSession()
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun hasMicrophone(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    @Suppress("DEPRECATION")
    private fun startVoiceSession() {
        (application as? MaiApp)?.voice?.startListening()
        finish()
        overridePendingTransition(0, 0)
    }
}
