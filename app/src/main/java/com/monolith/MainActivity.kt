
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

    private fun accountPreferences() = getSharedPreferences("monolith_demo_session", MODE_PRIVATE)

    private fun readLocalAccounts(): org.json.JSONArray {
        val prefs = accountPreferences()
        val saved = prefs.getString("local_accounts_json", null)
        if (saved != null) {
            return try { org.json.JSONArray(saved) } catch (_: Exception) { org.json.JSONArray() }
        }

        val accounts = org.json.JSONArray()
        accounts.put(org.json.JSONObject()
            .put("id", "06666678")
            .put("userId", "06666678")
            .put("name", "الحساب الرئيسي")
            .put("color", "#1877F2")
            .put("styleId", 1)
            .put("passwordSha256", hashDemoPassword("123")))

        val oldUser = prefs.getString("registered_user_id", null)
        val oldHash = prefs.getString("registered_password_sha256", null)
        if (!oldUser.isNullOrBlank() && !oldHash.isNullOrBlank() && oldUser != "06666678") {
            val first = prefs.getString("registered_first_name", "").orEmpty()
            val last = prefs.getString("registered_last_name", "").orEmpty()
            accounts.put(org.json.JSONObject()
                .put("id", oldUser)
                .put("userId", oldUser)
                .put("name", listOf(first, last).filter { it.isNotBlank() }.joinToString(" ").ifBlank { oldUser })
                .put("color", "#0f9d8a")
                .put("styleId", 2)
                .put("passwordSha256", oldHash))
        }
        prefs.edit().putString("local_accounts_json", accounts.toString()).commit()
        if (!prefs.contains("active_account_id")) {
            val active = if (prefs.getBoolean("demo_authenticated", false) && !oldUser.isNullOrBlank()) oldUser else "06666678"
            prefs.edit().putString("active_account_id", active).commit()
        }
        return accounts
    }

    private fun saveLocalAccounts(accounts: org.json.JSONArray): Boolean =
        accountPreferences().edit().putString("local_accounts_json", accounts.toString()).commit()

    private fun accountIndex(accounts: org.json.JSONArray, id: String): Int {
        for (i in 0 until accounts.length()) {
            if (accounts.optJSONObject(i)?.optString("id") == id) return i
        }
        return -1
    }

    private inner class ControlCenterBridge {
        @JavascriptInterface
        fun getActiveAccountId(): String =
            accountPreferences().getString("active_account_id", "06666678") ?: "06666678"

        @JavascriptInterface
        fun getLocalAccountsJson(): String {
            val accounts = readLocalAccounts()
            val activeId = accountPreferences().getString("active_account_id", "06666678")
            val publicAccounts = org.json.JSONArray()
            for (i in 0 until accounts.length()) {
                val item = accounts.optJSONObject(i) ?: continue
                publicAccounts.put(org.json.JSONObject()
                    .put("id", item.optString("id"))
                    .put("name", item.optString("name"))
                    .put("color", item.optString("color", "#1877F2"))
                    .put("styleId", item.optInt("styleId", 1))
                    .put("active", item.optString("id") == activeId))
            }
            return publicAccounts.toString()
        }

        @JavascriptInterface
        fun authenticateDemoLogin(user: String, password: String): Boolean {
            val accounts = readLocalAccounts()
            val index = (0 until accounts.length()).firstOrNull { i ->
                val item = accounts.optJSONObject(i) ?: return@firstOrNull false
                item.optString("userId") == user.trim() &&
                    item.optString("passwordSha256") == hashDemoPassword(password)
            } ?: return false

            val id = accounts.optJSONObject(index)?.optString("id") ?: return false
            val saved = accountPreferences().edit()
                .putString("active_account_id", id)
                .putBoolean("demo_authenticated", true)
                .remove("pending_account_id")
                .commit()
            if (!saved) return false

            runOnUiThread {
                controlCenter.loadUrl("file:///android_asset/monolith_control_center.html")
            }
            return true
        }

        @JavascriptInterface
        fun createLocalDemoAccount(user: String, password: String, firstName: String, lastName: String): Boolean {
            val cleanUser = user.trim()
            val cleanFirst = firstName.trim()
            val cleanLast = lastName.trim()
            if (cleanUser.isBlank() || cleanUser == "06666678" ||
                password.length < 6 || cleanFirst.isBlank() || cleanLast.isBlank()) return false

            val accounts = readLocalAccounts()
            if (accountIndex(accounts, cleanUser) >= 0) return false

            val next = org.json.JSONObject()
                .put("id", cleanUser)
                .put("userId", cleanUser)
                .put("name", "$cleanFirst $cleanLast")
                .put("color", "#0f9d8a")
                .put("styleId", (accounts.length() % 3) + 1)
                .put("passwordSha256", hashDemoPassword(password))
            accounts.put(next)
            return accountPreferences().edit()
                .putString("local_accounts_json", accounts.toString())
                .putString("pending_account_id", cleanUser)
                .commit()
        }

        @JavascriptInterface
        fun completeLocalRegistration() {
            val prefs = accountPreferences()
            val pendingId = prefs.getString("pending_account_id", null) ?: return
            val accounts = readLocalAccounts()
            if (accountIndex(accounts, pendingId) < 0) return
            val saved = prefs.edit()
                .putString("active_account_id", pendingId)
                .putBoolean("demo_authenticated", true)
                .remove("pending_account_id")
                .commit()
            if (!saved) return
            runOnUiThread {
                controlCenter.loadUrl("file:///android_asset/monolith_control_center.html")
            }
        }

        @JavascriptInterface
        fun switchLocalAccount(id: String): Boolean {
            val accounts = readLocalAccounts()
            if (accountIndex(accounts, id) < 0) return false
            val saved = accountPreferences().edit()
                .putString("active_account_id", id)
                .putBoolean("demo_authenticated", true)
                .commit()
            if (!saved) return false
            runOnUiThread {
                controlCenter.loadUrl("file:///android_asset/monolith_control_center.html")
            }
            return true
        }

        @JavascriptInterface
        fun updateLocalAccount(id: String, name: String, color: String): Boolean {
            val cleanName = name.trim()
            if (cleanName.isBlank() || cleanName.length > 24 ||
                !color.matches(Regex("^#[0-9a-fA-F]{6}$"))) return false
            val accounts = readLocalAccounts()
            val index = accountIndex(accounts, id)
            if (index < 0) return false
            val item = accounts.optJSONObject(index) ?: return false
            item.put("name", cleanName).put("color", color)
            return saveLocalAccounts(accounts)
        }

        @JavascriptInterface
        fun removeLocalAccount(id: String): Boolean {
            val accounts = readLocalAccounts()
            val index = accountIndex(accounts, id)
            if (index < 0 || accounts.length() <= 1) return false
            val remaining = org.json.JSONArray()
            for (i in 0 until accounts.length()) {
                if (i != index) remaining.put(accounts.getJSONObject(i))
            }
            val prefs = accountPreferences()
            val wasActive = prefs.getString("active_account_id", null) == id
            val editor = prefs.edit().putString("local_accounts_json", remaining.toString())
            if (prefs.getString("registered_user_id", null) == id) {
                editor.remove("registered_user_id")
                    .remove("registered_password_sha256")
                    .remove("registered_first_name")
                    .remove("registered_last_name")
            }
            if (wasActive) {
                editor.putString("active_account_id", remaining.getJSONObject(0).optString("id"))
                    .putBoolean("demo_authenticated", true)
            }
            return editor.commit()
        }

        @JavascriptInterface
        fun beginAddLocalAccount() {
            accountPreferences().edit().remove("pending_account_id").commit()
            runOnUiThread {
                controlCenter.loadUrl("file:///android_asset/monolith_account_registration.html")
            }
        }

        @JavascriptInterface
        fun logoutCurrentAccount() {
            val saved = accountPreferences().edit()
                .putBoolean("demo_authenticated", false)
                .remove("pending_account_id")
                .commit()
            if (!saved) return
            runOnUiThread {
                controlCenter.loadUrl("file:///android_asset/monolith_account_registration.html")
            }
        }

        @JavascriptInterface
        fun openSocial() {
            runOnUiThread { startActivity(Intent(this@MainActivity, SocialActivity::class.java)) }
        }

        @JavascriptInterface
        fun openFileManager() {
            runOnUiThread { startActivity(Intent(this@MainActivity, FileManagerActivity::class.java)) }
        }

        @JavascriptInterface
        fun openSettings() {
            runOnUiThread { MonolithControlPopup.show(this@MainActivity) }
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
