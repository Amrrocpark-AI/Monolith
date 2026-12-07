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
        fun onVolumePanelRequested() {}
        fun onCameraRequested() {}

        fun onVolumeStateRequested(
            stream: String,
            requestId: String
        ) {}

        fun onVolumeLevelChanged(
            stream: String,
            percent: Int
        ) {}

        fun onVortexStateChanged(
            screenX: Float,
            screenY: Float,
            shown: Boolean,
            dragging: Boolean,
            absorbing: Boolean,
            mode: String
        ) {}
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

    @JavascriptInterface
    fun requestVolumePanel() {
        mainHandler.post {
            listener.onVolumePanelRequested()
        }
    }

    @JavascriptInterface
    fun requestCamera() {
        mainHandler.post {
            listener.onCameraRequested()
        }
    }
    @JavascriptInterface
    fun requestVolumeState(stream: String, requestId: String) {
        mainHandler.post {
            listener.onVolumeStateRequested(stream, requestId)
        }
    }

    @JavascriptInterface
    fun setVolumeLevel(stream: String, percent: Int) {
        mainHandler.post {
            listener.onVolumeLevelChanged(
                stream,
                percent.coerceIn(0, 100)
            )
        }
    }

    @JavascriptInterface
    fun updateVortexState(
        screenX: Float,
        screenY: Float,
        shown: Boolean,
        dragging: Boolean,
        absorbing: Boolean,
        mode: String
    ) {
        mainHandler.post {
            listener.onVortexStateChanged(
                screenX,
                screenY,
                shown,
                dragging,
                absorbing,
                if (mode == "galactic") "galactic" else "xyz"
            )
        }
    }
}
