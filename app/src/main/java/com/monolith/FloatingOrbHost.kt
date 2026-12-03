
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
    private val onCompact: () -> Unit = {}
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
        gravity = Gravity.TOP or Gravity.START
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
    }

    fun expand() {
        if (!attached || expanded) return

        compactStartX = layoutParams.x
        compactStartY = layoutParams.y

        val metrics = appContext.resources.displayMetrics
        val availableWidth = (metrics.widthPixels - dp(32)).coerceAtLeast(dp(1))
        val availableHeight = (metrics.heightPixels - dp(160)).coerceAtLeast(dp(1))

        layoutParams.width = minOf(dp(440), availableWidth)
        layoutParams.height = minOf(dp(420), availableHeight)
        layoutParams.x = (metrics.widthPixels - layoutParams.width) / 2
        layoutParams.y = (metrics.heightPixels - layoutParams.height) / 2

        windowManager.updateViewLayout(root, layoutParams)
        expanded = true
    }

private fun getVisibleOverlayBounds(): android.graphics.Rect {
    val bounds = android.graphics.Rect()
    root.getWindowVisibleDisplayFrame(bounds)

    if (bounds.isEmpty) {
        val metrics = appContext.resources.displayMetrics
        bounds.set(0, 0, metrics.widthPixels, metrics.heightPixels)
    }

    return bounds
}

fun compact() {
    if (!attached || !expanded) return

    layoutParams.width = dp(80)
    layoutParams.height = dp(80)

    val bounds = getVisibleOverlayBounds()
    val maxX = (bounds.right - layoutParams.width).coerceAtLeast(bounds.left)
    val maxY = (bounds.bottom - layoutParams.height).coerceAtLeast(bounds.top)

    layoutParams.x = compactStartX.coerceIn(bounds.left, maxX)
    layoutParams.y = compactStartY.coerceIn(bounds.top, maxY)

    windowManager.updateViewLayout(root, layoutParams)
    expanded = false
}

private fun beginDrag(x: Float, y: Float) {
    if (!attached || expanded) return

    dragging = true
    dragMoved = false
    dragStartX = x
    dragStartY = y
    windowStartX = layoutParams.x
    windowStartY = layoutParams.y
}

private fun moveDrag(x: Float, y: Float) {
    if (!dragging || !attached || expanded) return

    val deltaX = ((x - dragStartX) * density).toInt()
    val deltaY = ((y - dragStartY) * density).toInt()

    if (!dragMoved && abs(deltaX) <= 10 && abs(deltaY) <= 10) {
        return
    }

    dragMoved = true

    val bounds = getVisibleOverlayBounds()
    val maxX = (bounds.right - layoutParams.width).coerceAtLeast(bounds.left)
    val maxY = (bounds.bottom - layoutParams.height).coerceAtLeast(bounds.top)

    layoutParams.x = (windowStartX + deltaX).coerceIn(bounds.left, maxX)
    layoutParams.y = (windowStartY + deltaY).coerceIn(bounds.top, maxY)

    windowManager.updateViewLayout(root, layoutParams)
}

    private fun endDrag() {
        dragging = false
        dragMoved = false
    }

    fun destroy() {
        if (attached) {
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
