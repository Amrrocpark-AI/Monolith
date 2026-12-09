
package com.monolith

import android.annotation.SuppressLint
import android.graphics.Color
import android.os.Bundle
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity

/**
 * MONOLITH Social Hub
 *
 * Hosts the existing independent human-social interface:
 * app/src/main/assets/social_chat.html
 *
 * This Activity must remain isolated from AI Chat and its database.
 */
class SocialActivity : AppCompatActivity() {

    private lateinit var socialWebView: WebView

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        socialWebView = WebView(this).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )

            setBackgroundColor(Color.WHITE)

            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = false

                allowFileAccess = true
                allowContentAccess = false

                allowFileAccessFromFileURLs = false
                allowUniversalAccessFromFileURLs = false

                javaScriptCanOpenWindowsAutomatically = false
                setSupportMultipleWindows(false)
                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW

                builtInZoomControls = false
                displayZoomControls = false
                setSupportZoom(false)
            }

            webViewClient = WebViewClient()
            webChromeClient = WebChromeClient()
        }

        setContentView(socialWebView)

        socialWebView.loadUrl(
            "file:///android_asset/social_chat.html"
        )

        onBackPressedDispatcher.addCallback(
            this,
                        object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    if (::socialWebView.isInitialized &&
                        socialWebView.canGoBack()
                    ) {
                        socialWebView.goBack()
                    } else {
                        finish()
                    }
                }
                        }
        )
    }

    override fun onDestroy() {
        if (::socialWebView.isInitialized) {
            socialWebView.stopLoading()
            socialWebView.loadUrl("about:blank")
            socialWebView.removeAllViews()
            socialWebView.destroy()
        }

        super.onDestroy()
    }
}
