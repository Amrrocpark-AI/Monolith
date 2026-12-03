package com.monolith

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout

/**
 * Independent, non-touchable Android overlay that renders the bottom vortex.
 * The orb remains owned and moved by FloatingOrbHost.
 */
internal class FloatingVortexHost(context: Context) {

    private data class VortexState(
        val orbScreenX: Float,
        val orbScreenY: Float,
        val shown: Boolean,
        val dragging: Boolean,
        val absorbing: Boolean,
        val mode: String
    )

    private val appContext = context.applicationContext
    private val windowManager =
        appContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val density = appContext.resources.displayMetrics.density

    private fun dp(value: Int): Int = (value * density).toInt()

    private val root = FrameLayout(appContext).apply {
        setBackgroundColor(Color.TRANSPARENT)
        clipChildren = false
        clipToPadding = false
    }

    private var pageReady = false

    private val webView = WebView(appContext).apply {
        setBackgroundColor(Color.TRANSPARENT)
        setLayerType(View.LAYER_TYPE_HARDWARE, null)

        settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = false
            allowFileAccess = true
            allowContentAccess = false
            javaScriptCanOpenWindowsAutomatically = false
            setSupportMultipleWindows(false)
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        }

        webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                pageReady = true
                dispatchPendingState()
            }
        }

        loadUrl("file:///android_asset/floating_orb/vortex.html")
    }

    private val layoutParams = WindowManager.LayoutParams().apply {
        width = dp(260)
        height = dp(190)
        type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
        flags =
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        format = PixelFormat.TRANSLUCENT
        gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        y = dp(12)
        title = "MONOLITH Independent Vortex"
    }

    private var attached = false
    private var pendingState: VortexState? = null

    init {
        root.addView(
            webView,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )
    }

    fun show() {
        if (attached) return
        windowManager.addView(root, layoutParams)
        attached = true
        dispatchPendingState()
    }

    /**
     * Coordinates are absolute screen pixels, matching MotionEvent.rawX/rawY.
     */
    /**
     * Coordinates are absolute screen pixels, matching MotionEvent.rawX/rawY.
     */
    fun updateOrbState(
        orbScreenX: Float,
        orbScreenY: Float,
        shown: Boolean,
        dragging: Boolean,
        absorbing: Boolean,
        mode: String = "xyz"
    ) {
        pendingState = VortexState(
            orbScreenX = orbScreenX,
            orbScreenY = orbScreenY,
            shown = shown,
            dragging = dragging,
            absorbing = absorbing,
            mode = if (mode == "galactic") "galactic" else "xyz"
        )
        dispatchPendingState()
    }

    /**
     * Returns the actual center of the independent vortex window
     * in absolute screen pixels.
     */
    fun getCenterOnScreen(): Pair<Float, Float> {
        val location = IntArray(2)
        root.getLocationOnScreen(location)

        val actualWidth = root.width.takeIf { it > 0 }
            ?: layoutParams.width

        val actualHeight = root.height.takeIf { it > 0 }
            ?: layoutParams.height

        return Pair(
            location[0] + actualWidth / 2f,
            location[1] + actualHeight / 2f
        )
    }

    private fun dispatchPendingState() {
        val state = pendingState ?: return
        if (!attached || !pageReady) return

        root.post {
            if (!attached || !pageReady) return@post

            val location = IntArray(2)
            root.getLocationOnScreen(location)

            val localX = state.orbScreenX - location[0]
            val localY = state.orbScreenY - location[1]

            val script = "window.MonolithVortex && window.MonolithVortex.setState(" +
                "$localX,$localY,${state.shown},${state.dragging}," +
                "${state.absorbing},'${state.mode}');"

            webView.evaluateJavascript(script, null)
        }
    }

    fun destroy() {
        if (attached) {
            runCatching { windowManager.removeView(root) }
            attached = false
        }

        pageReady = false
        pendingState = null
        webView.stopLoading()
        webView.loadUrl("about:blank")
        webView.removeAllViews()
        webView.destroy()
    }
}
