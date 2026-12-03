package com.monolith

import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface

internal class FloatingOrbBridge(
    private val listener: Listener
) {
    interface Listener {
        fun onExpandRequested()
        fun onCompactRequested()
        fun onDragStarted(x: Float, y: Float)
        fun onDragMoved(x: Float, y: Float)
        fun onDragEnded()
    }

    private val mainHandler = Handler(Looper.getMainLooper())

    @JavascriptInterface
    fun requestExpand() {
        mainHandler.post { listener.onExpandRequested() }
    }

    @JavascriptInterface
    fun requestCompact() {
        mainHandler.post { listener.onCompactRequested() }
    }

    @JavascriptInterface
    fun beginNativeDrag(x: Float, y: Float) {
        mainHandler.post {
            listener.onDragStarted(x, y)
        }
    }

    @JavascriptInterface
    fun moveNativeDrag(x: Float, y: Float) {
        mainHandler.post {
            listener.onDragMoved(x, y)
        }
    }

    @JavascriptInterface
    fun endNativeDrag() {
        mainHandler.post {
            listener.onDragEnded()
        }
    }
}
