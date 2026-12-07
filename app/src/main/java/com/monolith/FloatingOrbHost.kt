
package com.monolith

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import kotlin.math.abs

internal class FloatingOrbHost(
    context: Context,
    private val onExpand: () -> Unit = {},
    private val onCompact: () -> Unit = {},
    private val onVolumePanelRequested: () -> Unit = {},
    private val onVolumeStateRequested: (String, String) -> Unit = { _, _ -> },
    private val onVolumeLevelChanged: (String, Int) -> Unit = { _, _ -> },
    private val getVortexCenterOnScreen: () -> Pair<Float, Float>? = { null },
    private val onVortexUpdate: (
        Float,
        Float,
        Boolean,
        Boolean,
        Boolean,
        String
    ) -> Unit = { _, _, _, _, _, _ -> },
    private val onCameraRequested: () -> Unit = {}
) {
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
            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?
            ): Boolean {
                val url = request?.url?.toString() ?: return true
                return !url.startsWith(
                    "file:///android_asset/floating_orb/"
                )
            }
        }

        loadUrl("file:///android_asset/floating_orb/index.html")
    }

    private val bridge = FloatingOrbBridge(
        object : FloatingOrbBridge.Listener {
            override fun onExpandRequested() {
                expand()
                onExpand()
            }

            override fun onCompactRequested() {
                compact()
                onCompact()
            }

            override fun onDragStarted(x: Float, y: Float) {
                beginDrag(x, y)
            }

            override fun onDragMoved(x: Float, y: Float) {
                moveDrag(x, y)
            }
            override fun onDragEnded() {
                endDrag()
            }
            override fun onVolumePanelRequested() {
                this@FloatingOrbHost.onVolumePanelRequested.invoke()
            }

            override fun onCameraRequested() {
                this@FloatingOrbHost.onCameraRequested.invoke()
            }

            override fun onVolumeStateRequested(
                stream: String,
                requestId: String
            ) {
                this@FloatingOrbHost.onVolumeStateRequested.invoke(
                    stream,
                    requestId
                )
            }

            override fun onVolumeLevelChanged(
                stream: String,
                percent: Int
            ) {
                this@FloatingOrbHost.onVolumeLevelChanged.invoke(
                    stream,
                    percent
                )
            }

            override fun onVortexStateChanged(
                screenX: Float,
                screenY: Float,
                shown: Boolean,
                dragging: Boolean,
                absorbing: Boolean,
                mode: String
            ) {
                onVortexUpdate(
                    screenX,
                    screenY,
                    shown,
                    dragging,
                    absorbing,
                    mode
                )
            }
        }
    )

    private val layoutParams = WindowManager.LayoutParams().apply {
        width = dp(80)
        height = dp(80)
        type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
        flags =
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        format = PixelFormat.TRANSLUCENT
       gravity = Gravity.TOP or Gravity.LEFT
        x = dp(24)
        y = dp(180)
        title = "MONOLITH Floating Orb"
    }

    private var attached = false
    private var expanded = false
    private var dragging = false
    private var dragMoved = false

    private var dragStartX = 0f
    private var dragStartY = 0f
    private var windowStartX = 0
    private var windowStartY = 0

    private var compactStartX = dp(24)
    private var compactStartY = dp(180)

    init {
        webView.addJavascriptInterface(bridge, "MonolithOrb")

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
        publishVortexState(shown = false)
    }

    fun sendVolumeState(
        requestId: String,
        stream: String,
        percent: Int,
        max: Int,
        current: Int
    ) {
        val payload = org.json.JSONObject()
            .put("requestId", requestId)
            .put("stream", stream)
            .put("percent", percent.coerceIn(0, 100))
            .put("max", max.coerceAtLeast(0))
            .put("current", current.coerceAtLeast(0))
            .toString()

        webView.post {
            if (!attached) return@post

            webView.evaluateJavascript(
                "window.onMonolithVolumeState?.($payload);",
                null
            )
        }
    }
    private fun publishVortexState(
        shown: Boolean = dragging,
        absorbing: Boolean = false
    ) {
        if (!attached) return

        val location = IntArray(2)
        root.getLocationOnScreen(location)

        val actualWidth = root.width.takeIf { it > 0 }
            ?: layoutParams.width

        val actualHeight = root.height.takeIf { it > 0 }
            ?: layoutParams.height

        val screenCenterX = location[0] + actualWidth / 2f
        val screenCenterY = location[1] + actualHeight / 2f

        onVortexUpdate(
            screenCenterX,
            screenCenterY,
            shown,
            dragging,
            absorbing,
            "xyz"
        )
    }

    fun expand() {
        if (!attached || expanded) return

        compactStartX = layoutParams.x
        compactStartY = layoutParams.y

        val bounds = getOverlayScreenBounds()

        layoutParams.width = minOf(dp(500), bounds.width()).coerceAtLeast(dp(1))
        layoutParams.height = bounds.height().coerceAtLeast(dp(1))

        layoutParams.x = bounds.left +
            (bounds.width() - layoutParams.width) / 2

        layoutParams.y = bounds.top +
            (bounds.height() - layoutParams.height) / 2

        windowManager.updateViewLayout(root, layoutParams)
        expanded = true
        publishVortexState(shown = false)
    }

    @Suppress("DEPRECATION")
    private fun getOverlayScreenBounds(): android.graphics.Rect {
        val metrics = android.util.DisplayMetrics()
        windowManager.defaultDisplay.getRealMetrics(metrics)

        val insets = root.rootWindowInsets

        val leftInset: Int
        val topInset: Int
        val rightInset: Int
        val bottomInset: Int

                if (insets != null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val cutout = insets.displayCutout

                leftInset = maxOf(
                    insets.systemWindowInsetLeft,
                    cutout?.safeInsetLeft ?: 0
                )

                topInset = maxOf(
                    insets.systemWindowInsetTop,
                    cutout?.safeInsetTop ?: 0
                )

                rightInset = maxOf(
                    insets.systemWindowInsetRight,
                    cutout?.safeInsetRight ?: 0
                )

                bottomInset = maxOf(
                    insets.systemWindowInsetBottom,
                    cutout?.safeInsetBottom ?: 0
                )
            } else {
                leftInset = insets.systemWindowInsetLeft
                topInset = insets.systemWindowInsetTop
                rightInset = insets.systemWindowInsetRight
                bottomInset = insets.systemWindowInsetBottom
            }
        } else {
            fun systemDimension(name: String): Int {
                val resourceId = appContext.resources.getIdentifier(
                    name,
                    "dimen",
                    "android"
                )

                return if (resourceId != 0) {
                    appContext.resources.getDimensionPixelSize(resourceId)
                } else {
                    0
                }
            }

            val landscape = metrics.widthPixels > metrics.heightPixels

            leftInset = 0
            topInset = systemDimension("status_bar_height")

            if (landscape) {
                rightInset = systemDimension("navigation_bar_width")
                bottomInset = 0
            } else {
                rightInset = 0
                bottomInset = systemDimension("navigation_bar_height")
            }
        }

        val left = leftInset.coerceIn(0, metrics.widthPixels)
        val top = topInset.coerceIn(0, metrics.heightPixels)

        val right = (metrics.widthPixels - rightInset)
            .coerceIn(left + 1, metrics.widthPixels)

        val bottom = (metrics.heightPixels - bottomInset)
            .coerceIn(top + 1, metrics.heightPixels)

        return android.graphics.Rect(left, top, right, bottom)
    }

    fun compact() {
        if (!attached || !expanded) return

        layoutParams.width = dp(80)
        layoutParams.height = dp(80)

        val bounds = getOverlayScreenBounds()

        val maxX = (bounds.right - layoutParams.width)
            .coerceAtLeast(bounds.left)

        val maxY = (bounds.bottom - layoutParams.height)
            .coerceAtLeast(bounds.top)

        layoutParams.x = compactStartX.coerceIn(bounds.left, maxX)
        layoutParams.y = compactStartY.coerceIn(bounds.top, maxY)

        windowManager.updateViewLayout(root, layoutParams)
        expanded = false
        publishVortexState(shown = false)
    }


    private fun beginDrag(x: Float, y: Float) {
        if (!attached) return

        dragging = true
        dragMoved = false

        dragStartX = x
        dragStartY = y

        windowStartX = layoutParams.x
        windowStartY = layoutParams.y

        if (!expanded) {
            getVortexCenterOnScreen()?.let { center ->
                val webViewLocation = IntArray(2)
                webView.getLocationOnScreen(webViewLocation)

                val localX = (center.first - webViewLocation[0]) / density
                val localY = (center.second - webViewLocation[1]) / density

                webView.evaluateJavascript(
                    "window.setMonolithExternalVortexCenter?.($localX, $localY);",
                    null
                )
            }

            publishVortexState(shown = true)
        }
    }

    private fun moveDrag(x: Float, y: Float) {
        if (!dragging || !attached) return

        val deltaX = ((x - dragStartX) * density).toInt()
        val deltaY = ((y - dragStartY) * density).toInt()

        if (!dragMoved && abs(deltaX) <= 10 && abs(deltaY) <= 10) {
            return
        }

        dragMoved = true

        val bounds = getOverlayScreenBounds()

        val maxX = (bounds.right - layoutParams.width)
            .coerceAtLeast(bounds.left)

        val maxY = (bounds.bottom - layoutParams.height)
            .coerceAtLeast(bounds.top)

        layoutParams.x = (windowStartX + deltaX)
            .coerceIn(bounds.left, maxX)

        layoutParams.y = (windowStartY + deltaY)
            .coerceIn(bounds.top, maxY)

        windowManager.updateViewLayout(root, layoutParams)

        if (!expanded) {
            getVortexCenterOnScreen()?.let { center ->
                val webViewLocation = IntArray(2)
                webView.getLocationOnScreen(webViewLocation)

                val localX = (center.first - webViewLocation[0]) / density
                val localY = (center.second - webViewLocation[1]) / density

                webView.evaluateJavascript(
                    "window.setMonolithExternalVortexCenter?.($localX, $localY);",
                    null
                )
            }

            publishVortexState(shown = true)
        }
    }
    private fun endDrag() {
        if (!attached) return

        dragging = false
        dragMoved = false

        publishVortexState(shown = false)
    }

    fun destroy() {
        if (attached) {
            dragging = false
            publishVortexState(shown = false)

            windowManager.removeView(root)
            attached = false
        }

        webView.removeJavascriptInterface("MonolithOrb")
        webView.stopLoading()
        webView.loadUrl("about:blank")
        webView.removeAllViews()
        webView.destroy()
    }
}
