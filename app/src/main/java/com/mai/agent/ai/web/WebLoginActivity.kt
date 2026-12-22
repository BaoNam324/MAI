package com.mai.agent.ai.web

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity

/**
 * Interactive login activity allowing the user to authenticate naturally into
 * Gemini Web / ChatGPT Web (handling 2FA & CAPTCHA) and persisting cookies
 * for WebSessionBridge.
 */
class WebLoginActivity : ComponentActivity() {

    private var webView: WebView? = null

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val targetUrl = intent.getStringExtra(EXTRA_URL) ?: WebProviderTarget.GEMINI_WEB.homeUrl

        val view = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.databaseEnabled = true
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(v: WebView?, url: String?) {
                    CookieManager.getInstance().flush()
                }
            }
        }

        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(view, true)

        webView = view
        setContentView(view)
        view.loadUrl(targetUrl)
    }

    override fun onPause() {
        CookieManager.getInstance().flush()
        super.onPause()
    }

    override fun onDestroy() {
        CookieManager.getInstance().flush()
        webView?.destroy()
        webView = null
        super.onDestroy()
    }

    companion object {
        private const val EXTRA_URL = "extra_web_login_url"

        fun launch(context: Context, target: WebProviderTarget) {
            val intent = Intent(context, WebLoginActivity::class.java).apply {
                putExtra(EXTRA_URL, target.homeUrl)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }
}
