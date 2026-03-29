package com.steerwheel.tv.webview

import android.annotation.SuppressLint
import android.content.Context
import android.util.Log
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import com.steerwheel.shared.SteerMessage

@SuppressLint("SetJavaScriptEnabled")
class GameWebView(context: Context) : WebView(context) {
    private var spoofJs: String = ""

    init {
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.mediaPlaybackRequiresUserGesture = false
        settings.useWideViewPort = true
        settings.loadWithOverviewMode = true
        settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
        setLayerType(LAYER_TYPE_HARDWARE, null)

        spoofJs = try {
            context.assets.open("gamepad_spoof_tv.js").bufferedReader().readText()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to load gamepad_spoof_tv.js", e)
            ""
        }

        webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                injectGamepadSpoof()
            }
        }
        webChromeClient = WebChromeClient()
    }

    private fun injectGamepadSpoof() {
        if (spoofJs.isNotEmpty()) {
            evaluateJavascript(spoofJs, null)
            Log.i(TAG, "Gamepad spoof injected")
        }
    }

    fun updateSteering(msg: SteerMessage.Orientation) {
        evaluateJavascript("window.__updateSteerWheel && window.__updateSteerWheel({steering:${msg.steering}})", null)
    }

    fun updateButton(msg: SteerMessage.Button) {
        val pressed = if (msg.pressed) "true" else "false"
        evaluateJavascript("window.__updateSteerWheelButton && window.__updateSteerWheelButton({name:'${msg.name}',pressed:$pressed})", null)
    }

    companion object { private const val TAG = "GameWebView" }
}
