
package com.monolith

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.ViewGroup
import android.webkit.PermissionRequest
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

/**
 * MONOLITH Social Hub
 *
 * Hosts the existing independent human-social interface.
 * Isolated from AI Chat and its database.
 */
class SocialActivity : AppCompatActivity() {

    private lateinit var socialWebView: WebView

    private var pendingImageCallback: ValueCallback<Array<Uri>>? = null
    private var pendingAudioRequest: PermissionRequest? = null

    private val imagePickerLauncher =
        registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
            pendingImageCallback?.onReceiveValue(
                uri?.let { arrayOf(it) }
            )
            pendingImageCallback = null
        }

    private val audioPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            val request = pendingAudioRequest
            pendingAudioRequest = null

            if (request == null) return@registerForActivityResult

            if (
                granted &&
                isTrustedAudioRequest(request)
            ) {
                request.grant(
                    arrayOf(PermissionRequest.RESOURCE_AUDIO_CAPTURE)
                )
            } else {
                request.deny()
            }
        }

    private fun isTrustedAudioRequest(
        request: PermissionRequest
    ): Boolean {
        val origin = request.origin

        val isLocalAsset =
            origin.scheme == "file" &&
            origin.path?.startsWith("/android_asset/") == true

        val onlyAudioRequested =
            request.resources.size == 1 &&
            request.resources[0] ==
                PermissionRequest.RESOURCE_AUDIO_CAPTURE

        return isLocalAsset && onlyAudioRequested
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

                override fun onPermissionRequest(
                    request: PermissionRequest
                ) {
                    runOnUiThread {
                        if (!isTrustedAudioRequest(request)) {
                            request.deny()
                            return@runOnUiThread
                        }

                        if (
                            ContextCompat.checkSelfPermission(
                                this@SocialActivity,
                                Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED
                        ) {
                            request.grant(
                                arrayOf(
                                    PermissionRequest.RESOURCE_AUDIO_CAPTURE
                                )
                            )
                        } else {
                            pendingAudioRequest?.deny()
                            pendingAudioRequest = request

                            audioPermissionLauncher.launch(
                                Manifest.permission.RECORD_AUDIO
                            )
                        }
                    }
                }

                override fun onPermissionRequestCanceled(
                    request: PermissionRequest
                ) {
                    if (pendingAudioRequest === request) {
                        pendingAudioRequest = null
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
                    if (
                        ::socialWebView.isInitialized &&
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

        pendingAudioRequest?.deny()
        pendingAudioRequest = null

        if (::socialWebView.isInitialized) {
            socialWebView.stopLoading()
            socialWebView.loadUrl("about:blank")
            socialWebView.removeAllViews()
            socialWebView.destroy()
        }

        super.onDestroy()
    }
}
