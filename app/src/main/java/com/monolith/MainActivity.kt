
package com.monolith

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.webkit.JavascriptInterface
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    private lateinit var controlCenter: WebView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        controlCenter = WebView(this).apply {
            setBackgroundColor(Color.TRANSPARENT)

            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                allowFileAccess = true
                allowContentAccess = false
                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            }

            webViewClient = WebViewClient()
            addJavascriptInterface(
                ControlCenterBridge(),
                "MonolithAndroid"
            )
        }

        setContentView(
            FrameLayout(this).apply {
                addView(
                    controlCenter,
                    FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT
                    )
                )
            }
        )

        val demoSession = getSharedPreferences(
            "monolith_demo_session",
            MODE_PRIVATE
        )
        val hasDemoSession = demoSession.getBoolean("demo_authenticated", false)

        controlCenter.loadUrl(
            if (hasDemoSession) {
                "file:///android_asset/monolith_control_center.html"
            } else {
                "file:///android_asset/monolith_account_registration.html"
            }
        )
    }

    private inner class ControlCenterBridge {

        @JavascriptInterface
        fun authenticateDemoLogin(user: String, password: String): Boolean {
            if (user != "06666678" || password != "123") {
                return false
            }

            runOnUiThread {
                getSharedPreferences(
                    "monolith_demo_session",
                    MODE_PRIVATE
                ).edit()
                    .putBoolean("demo_authenticated", true)
                    .apply()

                controlCenter.loadUrl(
                    "file:///android_asset/monolith_control_center.html"
                )
            }
            return true
        }

        @JavascriptInterface
        fun openSocial() {
            runOnUiThread {
                startActivity(
                    Intent(this@MainActivity, SocialActivity::class.java)
                )
            }
        }

        @JavascriptInterface
        fun openFileManager() {
            runOnUiThread {
                startActivity(
                    Intent(this@MainActivity, FileManagerActivity::class.java)
                )
            }
        }

        @JavascriptInterface
        fun openSettings() {
            runOnUiThread {
                MonolithControlPopup.show(this@MainActivity)
            }
        }
    }

    override fun onDestroy() {
        if (::controlCenter.isInitialized) {
            controlCenter.apply {
                stopLoading()
                removeJavascriptInterface("MonolithAndroid")
                destroy()
            }
        }
        super.onDestroy()
    }
}
