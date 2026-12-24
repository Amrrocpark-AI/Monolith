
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

    private fun hashDemoPassword(password: String): String {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
            .digest(password.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { byte ->
            "%02x".format(byte.toInt() and 0xff)
        }
    }

    private inner class ControlCenterBridge {

        @JavascriptInterface
        fun authenticateDemoLogin(user: String, password: String): Boolean {
            val preferences = getSharedPreferences(
                "monolith_demo_session",
                MODE_PRIVATE
            )
            val isPresetDemoAccount = user == "06666678" && password == "123"
            val storedUser = preferences.getString("registered_user_id", null)
            val storedPasswordHash = preferences.getString("registered_password_sha256", null)
            val isRegisteredLocalAccount =
                user == storedUser &&
                storedPasswordHash != null &&
                hashDemoPassword(password) == storedPasswordHash

            if (!isPresetDemoAccount && !isRegisteredLocalAccount) {
                return false
            }

            val sessionSaved = preferences.edit()
                .putBoolean("demo_authenticated", true)
                .commit()
            if (!sessionSaved) {
                return false
            }

            runOnUiThread {
                controlCenter.loadUrl(
                    "file:///android_asset/monolith_control_center.html"
                )
            }
            return true
        }

        @JavascriptInterface
        fun createLocalDemoAccount(
            user: String,
            password: String,
            firstName: String,
            lastName: String
        ): Boolean {
            val cleanUser = user.trim()
            if (
                cleanUser.isBlank() ||
                cleanUser == "06666678" ||
                password.length < 6 ||
                firstName.isBlank() ||
                lastName.isBlank()
            ) {
                return false
            }

            val preferences = getSharedPreferences(
                "monolith_demo_session",
                MODE_PRIVATE
            )
            if (preferences.contains("registered_user_id")) {
                return false
            }

            return preferences.edit()
                .putString("registered_user_id", cleanUser)
                .putString("registered_password_sha256", hashDemoPassword(password))
                .putString("registered_first_name", firstName.trim())
                .putString("registered_last_name", lastName.trim())
                .commit()
        }

        @JavascriptInterface
        fun completeLocalRegistration() {
            val preferences = getSharedPreferences(
                "monolith_demo_session",
                MODE_PRIVATE
            )
            if (
                !preferences.contains("registered_user_id") ||
                !preferences.contains("registered_password_sha256")
            ) {
                return
            }

            val sessionSaved = preferences.edit()
                .putBoolean("demo_authenticated", true)
                .commit()
            if (!sessionSaved) {
                return
            }

            runOnUiThread {
                controlCenter.loadUrl(
                    "file:///android_asset/monolith_control_center.html"
                )
            }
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
