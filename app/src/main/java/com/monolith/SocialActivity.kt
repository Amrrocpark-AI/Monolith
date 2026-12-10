
package com.monolith

import android.annotation.SuppressLint
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.ViewGroup
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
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

    private var pendingImageCallback: ValueCallback<Array<Uri>>? = null

    private val imagePickerLauncher =
        registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
            pendingImageCallback?.onReceiveValue(
                uri?.let { arrayOf(it) }
            )
            pendingImageCallback = null
        }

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
                domStorageEnabled = true
                allowFileAccess = true
                allowContentAccess = true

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

            webChromeClient = object : WebChromeClient() {
                override fun onShowFileChooser(
                    webView: WebView?,
                    filePathCallback: ValueCallback<Array<Uri>>?,
                    fileChooserParams: FileChooserParams?
                ): Boolean {
                    pendingImageCallback?.onReceiveValue(null)
                    pendingImageCallback = filePathCallback

                    if (filePathCallback == null) {
                        return false
                    }

                    return try {
                        imagePickerLauncher.launch("image/*")
                        true
                    } catch (error: Exception) {
                        pendingImageCallback?.onReceiveValue(null)
                        pendingImageCallback = null
                        false
                    }
                }
            }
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
        pendingImageCallback?.onReceiveValue(null)
        pendingImageCallback = null

        if (::socialWebView.isInitialized) {
            socialWebView.stopLoading()
            socialWebView.loadUrl("about:blank")
            socialWebView.removeAllViews()
            socialWebView.destroy()
        }

        super.onDestroy()
    }
}
