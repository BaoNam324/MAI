package com.mai.agent.ai.web

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import com.mai.agent.ai.AiProvider
import com.mai.agent.ai.AiRequest
import com.mai.agent.ai.AiStreamEvent
import com.mai.agent.ai.ProviderCapabilities
import com.mai.agent.ai.ProviderMode
import com.mai.agent.ai.schema.StreamJsonParser
import com.mai.agent.ai.schema.SystemPrompts
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import org.json.JSONObject

/**
 * Web Account Session Bridge (Gemini Web / ChatGPT Web):
 * Uses persistent CookieManager + DOM Injection (evaluateJavascript + MutationObserver)
 * to simulate real user input, avoid CAPTCHA/account bans, and extract the first
 * balanced ActionEnvelope via StreamJsonParser.
 */
class WebSessionBridge(
    private val appContext: Context,
    private val target: WebProviderTarget,
) : AiProvider {

    override val id: String = target.id
    override val displayName: String = target.displayName
    override val mode: ProviderMode = ProviderMode.WEB_SESSION_BRIDGE
    override val capabilities: ProviderCapabilities = ProviderCapabilities(
        supportsNativeToolCalling = false,
        supportsStreaming = true,
        supportsVision = false,
        requiresManualWebLogin = true,
    )

    private val mainHandler = Handler(Looper.getMainLooper())

    override suspend fun isReady(): Boolean {
        val cookies = CookieManager.getInstance().getCookie(target.homeUrl).orEmpty()
        return cookies.isNotBlank()
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun streamActions(request: AiRequest): Flow<AiStreamEvent> = callbackFlow {
        val parser = StreamJsonParser()
        var webView: WebView? = null
        var settled = false

        val fullPrompt = buildString {
            append(SystemPrompts.WEB_BRIDGE_PROMPT).append("\n\n")
            append("Mục tiêu: ").append(request.userGoal).append("\n")
            append("Màn hình hiện tại:\n").append(request.snapshot.toCompactPrompt())
        }

        val bridge = object {
            @JavascriptInterface
            fun onDomText(latestText: String) {
                if (settled) return
                parser.reset()
                val envelope = runCatching { parser.feedAndDecode(latestText) }.getOrNull()
                if (envelope != null) {
                    settled = true
                    trySend(AiStreamEvent.EnvelopeReady(envelope, earlyAborted = true))
                    close()
                }
            }

            @JavascriptInterface
            fun onDomError(message: String) {
                if (settled) return
                settled = true
                trySend(AiStreamEvent.Failure("Web Bridge (${target.displayName}): $message"))
                close()
            }
        }

        mainHandler.post {
            val view = WebView(appContext).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                addJavascriptInterface(bridge, "MaiBridge")
                webViewClient = object : WebViewClient() {
                    override fun onPageFinished(v: WebView?, url: String?) {
                        if (settled) return
                        v?.evaluateJavascript(buildInjectionScript(fullPrompt), null)
                    }
                }
            }
            CookieManager.getInstance().setAcceptCookie(true)
            CookieManager.getInstance().setAcceptThirdPartyCookies(view, true)
            webView = view
            view.loadUrl(target.homeUrl)
        }

        awaitClose {
            mainHandler.post {
                webView?.stopLoading()
                webView?.destroy()
                webView = null
            }
        }
    }

    private fun buildInjectionScript(prompt: String): String {
        val escapedPrompt = JSONObject.quote(prompt)
        val inputSels = target.inputSelectors.joinToString(",") { JSONObject.quote(it) }
        val sendSels = target.sendSelectors.joinToString(",") { JSONObject.quote(it) }
        val respSels = target.responseSelectors.joinToString(",") { JSONObject.quote(it) }

        return """
            (function() {
              const inputSelectors = [$inputSels];
              const sendSelectors = [$sendSels];
              const respSelectors = [$respSels];
              const promptText = $escapedPrompt;

              function pick(list) {
                for (const s of list) {
                  const el = document.querySelector(s);
                  if (el) return el;
                }
                return null;
              }

              function startObserver(initialCount) {
                const observer = new MutationObserver(() => {
                  for (const s of respSelectors) {
                    const nodes = document.querySelectorAll(s);
                    if (nodes.length > initialCount) {
                      const last = nodes[nodes.length - 1];
                      const txt = (last.innerText || last.textContent || '').trim();
                      if (txt.includes('{') && txt.includes('}')) {
                        window.MaiBridge.onDomText(txt);
                      }
                    }
                  }
                });
                observer.observe(document.body, { childList: true, subtree: true, characterData: true });
              }

              setTimeout(() => {
                const input = pick(inputSelectors);
                if (!input) {
                  window.MaiBridge.onDomError('Chưa tìm thấy ô nhập liệu — hãy đăng nhập tài khoản Web trong Cài đặt.');
                  return;
                }
                let baseline = 0;
                for (const s of respSelectors) {
                  baseline = Math.max(baseline, document.querySelectorAll(s).length);
                }
                startObserver(baseline);

                input.focus();
                if (input.tagName === 'TEXTAREA') {
                  input.value = promptText;
                  input.dispatchEvent(new Event('input', { bubbles: true }));
                } else {
                  input.innerText = promptText;
                  input.dispatchEvent(new InputEvent('input', { bubbles: true }));
                }

                setTimeout(() => {
                  const sendBtn = pick(sendSelectors);
                  if (sendBtn) {
                    sendBtn.click();
                  } else {
                    input.dispatchEvent(new KeyboardEvent('keydown', { key: 'Enter', code: 'Enter', bubbles: true }));
                  }
                }, 250);
              }, 1400);
            })();
        """.trimIndent()
    }
}
