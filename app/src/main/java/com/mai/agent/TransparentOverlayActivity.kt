package com.mai.agent

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.core.content.ContextCompat

/**
 * Activity trong suốt để ghim vào Smart Sidebar / gọi từ Quick Settings Tile.
 * Chỉ tồn tại trong tích tắc: xin quyền micro nếu thiếu, gọi phiên giọng nói, rồi finish.
 */
class TransparentOverlayActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (hasMicrophone()) {
            startVoiceSession()
        } else {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQUEST_MIC)
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray,
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_MIC) {
            startVoiceSession()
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

    companion object {
        private const val REQUEST_MIC = 7201
    }
}
